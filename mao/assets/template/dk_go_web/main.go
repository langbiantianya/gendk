package main

import (
	"fmt"
	"log"
	"os"
	"path/filepath"
	"strings"

	"{{.ModuleName}}/config"
	"{{.ModuleName}}/lib"
	"{{.ModuleName}}/logging"
	"{{.ModuleName}}/middleware"
	"{{.ModuleName}}/router"

	"github.com/gin-contrib/cors"
	"github.com/gin-gonic/gin"
	"github.com/sirupsen/logrus"
)

func main() {
	logPaths, err := resolveLogPaths()
	if err != nil {
		logrus.WithError(err).Fatal("Resolve application log path failed")
	}
	logOutput := logrus.StandardLogger().Out
	if logPaths.Deployed {
		logWriter, err := logging.New(logging.Options{
			Directory:     logPaths.Directory,
			RetentionDays: config.Conf.LogRotation.RetentionDays,
		})
		if err != nil {
			logrus.WithError(err).Fatal("Daily application log initialization failed")
		}
		defer logWriter.Close()
		logrus.SetOutput(logWriter)
		log.SetOutput(logWriter)
		logOutput = logWriter
		logrus.Infof("Daily application log rotation enabled: directory=%s retention_days=%d", logPaths.Directory, config.Conf.LogRotation.RetentionDays)
	}

	logrus.Infof("active config file : %s", config.ActiveConfigFile())
	lib.Banner(config.Conf, logOutput)
	gin.SetMode(config.Conf.Server.Mode)
	r := gin.New()
	r.Use(gin.RecoveryWithWriter(logOutput))
	r.Use(middleware.Log())
	r.Use(cors.Default())
	router.RegisterRouter(r)
	addr := fmt.Sprintf("%s:%d", config.Conf.Server.Host, config.Conf.Server.Port)
	if config.Conf.Server.Mode == gin.ReleaseMode {
		logrus.Infof("Listening and serving HTTP on %s", addr)
	}
	if err := r.Run(addr); err != nil {
		logrus.WithError(err).Fatal("HTTP server stopped unexpectedly")
	}
}

type binaryLogPaths struct {
	Directory string
	Deployed  bool
}

func resolveLogPaths() (binaryLogPaths, error) {
	executable, err := os.Executable()
	if err != nil {
		return binaryLogPaths{}, fmt.Errorf("locate executable: %w", err)
	}
	if resolved, err := filepath.EvalSymlinks(executable); err == nil {
		executable = resolved
	}
	return logPathsForBinary(executable, os.Getenv("DINGKAI_BASE"))
}

// logPathsForBinary derives product and module from the last two directories
// of the final executable path. Logging is enabled only when DINGKAI_BASE is
// set and the executable is installed under <DINGKAI_BASE>/program/.
func logPathsForBinary(executable, runtimeBase string) (binaryLogPaths, error) {
	runtimeBase = strings.TrimSpace(runtimeBase)
	if runtimeBase == "" {
		return binaryLogPaths{}, nil
	}
	executable = canonicalPath(executable)
	if executable == "" || executable == "." {
		return binaryLogPaths{}, fmt.Errorf("executable path is empty")
	}

	resolvedBase := canonicalPath(runtimeBase)
	programRoot := filepath.Join(resolvedBase, "program")
	relativeModuleDir, err := filepath.Rel(programRoot, filepath.Dir(executable))
	if err != nil || !isProductModulePath(relativeModuleDir) {
		return binaryLogPaths{}, nil
	}
	parts := strings.Split(relativeModuleDir, string(filepath.Separator))
	return binaryLogPaths{
		Directory: filepath.Join(resolvedBase, "logs", parts[0], parts[1]),
		Deployed:  true,
	}, nil
}

func canonicalPath(path string) string {
	absolute, err := filepath.Abs(path)
	if err == nil {
		path = absolute
	}
	if resolved, err := filepath.EvalSymlinks(path); err == nil {
		path = resolved
	}
	return filepath.Clean(path)
}

func isProductModulePath(relative string) bool {
	if relative == "." || relative == ".." || strings.HasPrefix(relative, ".."+string(filepath.Separator)) {
		return false
	}
	parts := strings.Split(relative, string(filepath.Separator))
	return len(parts) == 2 && validPathComponent(parts[0]) && validPathComponent(parts[1])
}

func validPathComponent(value string) bool {
	return value != "" && value != "." && value != ".." && !strings.ContainsAny(value, `/\`)
}
