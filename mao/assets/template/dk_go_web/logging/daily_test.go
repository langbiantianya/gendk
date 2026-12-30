package logging

import (
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"testing"
	"time"
)

func TestDailyWriterUsesAppLogAndArchivesPreviousDay(t *testing.T) {
	location := time.FixedZone("test", 8*60*60)
	now := time.Date(2026, 1, 1, 10, 0, 0, 0, location)
	directory := t.TempDir()
	w, err := newDailyWriter(Options{Directory: directory, RetentionDays: 15}, func() time.Time { return now }, location)
	if err != nil {
		t.Fatalf("create writer: %v", err)
	}
	defer w.Close()

	if _, err := w.Write([]byte("day-1-first\n")); err != nil {
		t.Fatal(err)
	}
	now = now.Add(2 * time.Hour)
	if _, err := w.Write([]byte("day-1-second\n")); err != nil {
		t.Fatal(err)
	}
	assertLogFileContents(t, filepath.Join(directory, "app.log"), "day-1-first\nday-1-second\n")
	assertLogFileDoesNotExist(t, filepath.Join(directory, "app.2026.01.01.log"))

	now = time.Date(2026, 1, 2, 0, 0, 5, 0, location)
	if _, err := w.Write([]byte("day-2\n")); err != nil {
		t.Fatal(err)
	}
	assertLogFileContents(t, filepath.Join(directory, "app.2026.01.01.log"), "day-1-first\nday-1-second\n")
	assertLogFileContents(t, filepath.Join(directory, "app.log"), "day-2\n")
}

func TestDailyWriterKeepsActiveAndPreviousFourteenDays(t *testing.T) {
	location := time.FixedZone("test", 8*60*60)
	now := time.Date(2026, 1, 1, 10, 0, 0, 0, location)
	directory := t.TempDir()
	unrelated := filepath.Join(directory, "unrelated-2020-01-01.log")
	if err := os.WriteFile(unrelated, []byte("keep"), 0o600); err != nil {
		t.Fatal(err)
	}
	w, err := newDailyWriter(Options{Directory: directory, RetentionDays: 15}, func() time.Time { return now }, location)
	if err != nil {
		t.Fatalf("create writer: %v", err)
	}
	defer w.Close()

	for offset := 0; offset < 16; offset++ {
		now = time.Date(2026, 1, 1+offset, 12, 0, 0, 0, location)
		if _, err := w.Write([]byte(fmt.Sprintf("day-%02d\n", offset+1))); err != nil {
			t.Fatalf("write day %d: %v", offset+1, err)
		}
	}

	assertLogFileContents(t, filepath.Join(directory, "app.log"), "day-16\n")
	assertLogFileDoesNotExist(t, filepath.Join(directory, "app.2026.01.01.log"))
	for day := 2; day <= 15; day++ {
		path := filepath.Join(directory, fmt.Sprintf("app.2026.01.%02d.log", day))
		if _, err := os.Stat(path); err != nil {
			t.Fatalf("retained archive for day %d is missing: %v", day, err)
		}
	}
	archives, err := filepath.Glob(filepath.Join(directory, "app.????.??.??.log"))
	if err != nil {
		t.Fatal(err)
	}
	if len(archives) != 14 {
		t.Fatalf("retained %d archives, want 14 plus active app.log: %v", len(archives), archives)
	}
	if _, err := os.Stat(unrelated); err != nil {
		t.Fatalf("writer removed unrelated file: %v", err)
	}
}

func TestDailyWriterArchivesStaleAppLogOnStartup(t *testing.T) {
	location := time.FixedZone("test", 8*60*60)
	directory := t.TempDir()
	active := filepath.Join(directory, "app.log")
	if err := os.WriteFile(active, []byte("previous process\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	previousDay := time.Date(2026, 1, 2, 12, 0, 0, 0, location)
	if err := os.Chtimes(active, previousDay, previousDay); err != nil {
		t.Fatal(err)
	}
	now := time.Date(2026, 1, 3, 8, 0, 0, 0, location)

	w, err := newDailyWriter(Options{Directory: directory, RetentionDays: 15}, func() time.Time { return now }, location)
	if err != nil {
		t.Fatalf("create writer: %v", err)
	}
	defer w.Close()
	if _, err := w.Write([]byte("current process\n")); err != nil {
		t.Fatal(err)
	}

	assertLogFileContents(t, filepath.Join(directory, "app.2026.01.02.log"), "previous process\n")
	assertLogFileContents(t, active, "current process\n")
}

func TestDailyWriterMergesWhenSameDayArchiveAlreadyExists(t *testing.T) {
	location := time.FixedZone("test", 8*60*60)
	directory := t.TempDir()
	active := filepath.Join(directory, "app.log")
	if err := os.WriteFile(active, []byte("active tail\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	previousDay := time.Date(2026, 1, 2, 12, 0, 0, 0, location)
	if err := os.Chtimes(active, previousDay, previousDay); err != nil {
		t.Fatal(err)
	}
	archive := filepath.Join(directory, "app.2026.01.02.log")
	if err := os.WriteFile(archive, []byte("existing archive\n"), 0o600); err != nil {
		t.Fatal(err)
	}
	now := time.Date(2026, 1, 3, 8, 0, 0, 0, location)

	w, err := newDailyWriter(Options{Directory: directory, RetentionDays: 15}, func() time.Time { return now }, location)
	if err != nil {
		t.Fatalf("create writer: %v", err)
	}
	defer w.Close()
	assertLogFileContents(t, archive, "existing archive\nactive tail\n")
	assertLogFileContents(t, active, "")
}

func TestDailyWriterConcurrentWritesStayInActiveFile(t *testing.T) {
	directory := t.TempDir()
	w, err := New(Options{Directory: directory, RetentionDays: 15})
	if err != nil {
		t.Fatalf("create writer: %v", err)
	}
	defer w.Close()

	var wg sync.WaitGroup
	for i := 0; i < 20; i++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			if _, err := w.Write([]byte("line\n")); err != nil {
				t.Errorf("write: %v", err)
			}
		}()
	}
	wg.Wait()
	data, err := os.ReadFile(filepath.Join(directory, "app.log"))
	if err != nil {
		t.Fatal(err)
	}
	if lines := strings.Count(string(data), "line\n"); lines != 20 {
		t.Fatalf("active log has %d lines, want 20", lines)
	}
}

func TestDailyWriterCloseRejectsFurtherWrites(t *testing.T) {
	w, err := New(Options{Directory: t.TempDir(), RetentionDays: 15})
	if err != nil {
		t.Fatalf("create writer: %v", err)
	}
	if err := w.Close(); err != nil {
		t.Fatalf("close writer: %v", err)
	}
	if err := w.Close(); err != nil {
		t.Fatalf("second close: %v", err)
	}
	if _, err := w.Write([]byte("after close")); !errors.Is(err, os.ErrClosed) {
		t.Fatalf("write after close error = %v, want os.ErrClosed", err)
	}
}

func TestDailyWriterRejectsInvalidOptions(t *testing.T) {
	if _, err := New(Options{Directory: t.TempDir(), RetentionDays: -1}); err == nil {
		t.Fatal("negative retention was accepted")
	}
	if _, err := New(Options{RetentionDays: 15}); err == nil {
		t.Fatal("empty directory was accepted")
	}
}

func assertLogFileContents(t *testing.T, path, want string) {
	t.Helper()
	data, err := os.ReadFile(path)
	if err != nil {
		t.Fatalf("read %s: %v", path, err)
	}
	if string(data) != want {
		t.Fatalf("contents of %s = %q, want %q", path, data, want)
	}
}

func assertLogFileDoesNotExist(t *testing.T, path string) {
	t.Helper()
	if _, err := os.Stat(path); !errors.Is(err, os.ErrNotExist) {
		t.Fatalf("expected %s not to exist; stat error = %v", path, err)
	}
}
