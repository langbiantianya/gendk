package logging

import (
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

const (
	DefaultRetentionDays = 15
	activeFileName       = "app.log"
	archivePrefix        = "app."
	archiveSuffix        = ".log"
	dateLayout           = "2006.01.02"
)

// Options controls daily file retention. The active file is always app.log.
type Options struct {
	Directory     string
	RetentionDays int
}

// DailyWriter writes to app.log and archives it as app.yyyy.MM.DD.log when the
// calendar day changes. It is safe for concurrent use.
type DailyWriter struct {
	mu            sync.Mutex
	directory     string
	retentionDays int
	location      *time.Location
	now           func() time.Time
	currentDay    time.Time
	currentFile   *os.File
	closed        bool
}

func New(options Options) (*DailyWriter, error) {
	return newDailyWriter(options, time.Now, time.Local)
}

func newDailyWriter(options Options, now func() time.Time, location *time.Location) (*DailyWriter, error) {
	options.Directory = strings.TrimSpace(options.Directory)
	if options.Directory == "" {
		return nil, fmt.Errorf("logging directory 不能为空")
	}
	if options.RetentionDays == 0 {
		options.RetentionDays = DefaultRetentionDays
	}
	if options.RetentionDays < 1 {
		return nil, fmt.Errorf("log_rotation.retention_days 必须大于 0")
	}
	if location == nil {
		location = time.Local
	}
	if err := os.MkdirAll(options.Directory, 0o755); err != nil {
		return nil, fmt.Errorf("create log directory %q: %w", options.Directory, err)
	}

	w := &DailyWriter{
		directory:     options.Directory,
		retentionDays: options.RetentionDays,
		location:      location,
		now:           now,
	}
	startupTime := w.now().In(location)
	if _, err := w.ensureDayLocked(startupTime); err != nil {
		return nil, err
	}
	if err := w.pruneOldLocked(startupTime); err != nil {
		_ = w.Close()
		return nil, err
	}
	return w, nil
}

func (w *DailyWriter) Write(p []byte) (int, error) {
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.closed {
		return 0, os.ErrClosed
	}

	now := w.now().In(w.location)
	desiredDay := startOfDay(now, w.location)
	rotated, rotateErr := w.ensureDayLocked(now)
	if w.currentFile == nil || !w.currentDay.Equal(desiredDay) {
		return 0, rotateErr
	}
	n, writeErr := w.currentFile.Write(p)
	if writeErr != nil {
		return n, writeErr
	}
	if rotateErr != nil {
		return n, rotateErr
	}
	if rotated {
		if err := w.pruneOldLocked(now); err != nil {
			return n, err
		}
	}
	return n, nil
}

func (w *DailyWriter) Close() error {
	w.mu.Lock()
	defer w.mu.Unlock()
	if w.closed {
		return nil
	}
	w.closed = true
	if w.currentFile == nil {
		return nil
	}
	err := w.currentFile.Close()
	w.currentFile = nil
	return err
}

func (w *DailyWriter) ensureDayLocked(now time.Time) (bool, error) {
	desiredDay := startOfDay(now, w.location)
	if w.currentFile != nil && desiredDay.Equal(w.currentDay) {
		return false, nil
	}

	previousDay := w.currentDay
	if w.currentFile != nil {
		if err := w.currentFile.Close(); err != nil {
			w.currentFile = nil
			return false, fmt.Errorf("close active log: %w", err)
		}
		w.currentFile = nil
	}

	if !previousDay.IsZero() {
		if err := w.archiveActiveLocked(previousDay); err != nil {
			return false, err
		}
		w.currentDay = time.Time{}
	} else {
		info, err := os.Stat(filepath.Join(w.directory, activeFileName))
		switch {
		case err == nil:
			activeDay := startOfDay(info.ModTime(), w.location)
			if !activeDay.Equal(desiredDay) {
				if err := w.archiveActiveLocked(activeDay); err != nil {
					return false, err
				}
			}
		case errors.Is(err, os.ErrNotExist):
		default:
			return false, fmt.Errorf("stat active log: %w", err)
		}
	}

	path := filepath.Join(w.directory, activeFileName)
	file, err := os.OpenFile(path, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644)
	if err != nil {
		return false, fmt.Errorf("open active log %q: %w", path, err)
	}
	w.currentFile = file
	w.currentDay = desiredDay
	return true, nil
}

func (w *DailyWriter) archiveActiveLocked(day time.Time) error {
	source := filepath.Join(w.directory, activeFileName)
	target := filepath.Join(w.directory, archiveFileName(day))
	if _, err := os.Stat(target); errors.Is(err, os.ErrNotExist) {
		if err := os.Rename(source, target); err != nil && !errors.Is(err, os.ErrNotExist) {
			return fmt.Errorf("archive active log to %q: %w", target, err)
		}
		return nil
	} else if err != nil {
		return fmt.Errorf("stat archived log %q: %w", target, err)
	}

	// A crash or clock change can leave both files for the same date. Merge the
	// active content into the existing archive so one date still has one file.
	sourceFile, err := os.Open(source)
	if errors.Is(err, os.ErrNotExist) {
		return nil
	}
	if err != nil {
		return fmt.Errorf("open active log for merge: %w", err)
	}
	targetFile, err := os.OpenFile(target, os.O_APPEND|os.O_WRONLY, 0o644)
	if err != nil {
		_ = sourceFile.Close()
		return fmt.Errorf("open archived log for merge: %w", err)
	}
	if _, err := io.Copy(targetFile, sourceFile); err != nil {
		_ = sourceFile.Close()
		_ = targetFile.Close()
		return fmt.Errorf("merge active log into %q: %w", target, err)
	}
	if err := targetFile.Sync(); err != nil {
		_ = sourceFile.Close()
		_ = targetFile.Close()
		return fmt.Errorf("sync archived log %q: %w", target, err)
	}
	if err := targetFile.Close(); err != nil {
		_ = sourceFile.Close()
		return fmt.Errorf("close archived log %q: %w", target, err)
	}
	if err := sourceFile.Close(); err != nil {
		return fmt.Errorf("close merged active log: %w", err)
	}
	if err := os.Remove(source); err != nil {
		return fmt.Errorf("remove merged active log: %w", err)
	}
	return nil
}

func (w *DailyWriter) pruneOldLocked(now time.Time) error {
	entries, err := os.ReadDir(w.directory)
	if err != nil {
		return fmt.Errorf("read log directory %q: %w", w.directory, err)
	}
	cutoff := startOfDay(now, w.location).AddDate(0, 0, -(w.retentionDays - 1))
	var pruneErr error
	for _, entry := range entries {
		if entry.IsDir() {
			continue
		}
		fileDay, ok := parseArchiveDate(entry.Name(), w.location)
		if !ok || !fileDay.Before(cutoff) {
			continue
		}
		if err := os.Remove(filepath.Join(w.directory, entry.Name())); err != nil && !errors.Is(err, os.ErrNotExist) && pruneErr == nil {
			pruneErr = fmt.Errorf("remove expired log %q: %w", entry.Name(), err)
		}
	}
	return pruneErr
}

func archiveFileName(day time.Time) string {
	return archivePrefix + day.Format(dateLayout) + archiveSuffix
}

func parseArchiveDate(name string, location *time.Location) (time.Time, bool) {
	if !strings.HasPrefix(name, archivePrefix) || !strings.HasSuffix(name, archiveSuffix) {
		return time.Time{}, false
	}
	dateText := strings.TrimSuffix(strings.TrimPrefix(name, archivePrefix), archiveSuffix)
	if len(dateText) != len(dateLayout) {
		return time.Time{}, false
	}
	day, err := time.ParseInLocation(dateLayout, dateText, location)
	if err != nil || day.Format(dateLayout) != dateText {
		return time.Time{}, false
	}
	return day, true
}

func startOfDay(value time.Time, location *time.Location) time.Time {
	year, month, day := value.In(location).Date()
	return time.Date(year, month, day, 0, 0, 0, 0, location)
}
