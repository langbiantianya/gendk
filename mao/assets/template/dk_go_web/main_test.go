package main

import (
	"os"
	"path/filepath"
	"testing"

	"{{.ModuleName}}/config"
)

func TestApplicationLogRotationConfig(t *testing.T) {
	wantProfile := "application.toml"
	if profile := os.Getenv("PROFILE_ACTIVE"); profile != "" {
		wantProfile = "application-" + profile + ".toml"
	}
	if got := config.ActiveProfile(); got != wantProfile {
		t.Fatalf("active profile = %q, want %q", got, wantProfile)
	}
	if got, want := config.ActiveConfigFile(), filepath.Join("conf", wantProfile); got != want {
		t.Fatalf("active config file = %q, want %q", got, want)
	}
	if got := config.Conf.LogRotation.RetentionDays; got != 15 {
		t.Fatalf("retention days = %d, want 15", got)
	}
}

func TestLogPathsForBinaryUsesLastTwoDirectories(t *testing.T) {
	executable := filepath.Join("/opt/dingkai", "program", "custom_product", "custom_module", "server.exe")
	got, err := logPathsForBinary(executable, "/opt/dingkai")
	if err != nil {
		t.Fatalf("derive log paths: %v", err)
	}
	wantDirectory := filepath.Join("/opt/dingkai", "logs", "custom_product", "custom_module")
	if !got.Deployed || got.Directory != wantDirectory {
		t.Fatalf("paths = %+v, want directory %q", got, wantDirectory)
	}

	got, err = logPathsForBinary("/srv/runtime/program/renamed_product/renamed_module/server.exe", "")
	if err != nil {
		t.Fatalf("resolve non-deployed paths: %v", err)
	}
	if got.Deployed {
		t.Fatalf("logging enabled without DINGKAI_BASE: %+v", got)
	}
}

func TestLogPathsForBinaryDisablesRotationOutsideDeployment(t *testing.T) {
	cases := []struct {
		name       string
		executable string
		base       string
	}{
		{name: "source binary", executable: "/home/developer/repo/server.exe", base: "/opt/dingkai"},
		{name: "wrong program depth", executable: "/opt/dingkai/program/group/product/module/server.exe", base: "/opt/dingkai"},
		{name: "no environment", executable: "/opt/dingkai/program/product/module/server.exe", base: ""},
	}
	for _, testCase := range cases {
		t.Run(testCase.name, func(t *testing.T) {
			got, err := logPathsForBinary(testCase.executable, testCase.base)
			if err != nil {
				t.Fatalf("resolve paths: %v", err)
			}
			if got.Deployed || got.Directory != "" {
				t.Fatalf("non-deployed logging paths = %+v", got)
			}
		})
	}
}
