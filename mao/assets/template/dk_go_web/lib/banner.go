package lib

import (
	"fmt"
	"html/template"
	"io"
	"strings"

	"{{.ModuleName}}/public"
)

func Banner(data any, writer io.Writer) {
	content, err := public.StaticFs.ReadFile("banner.txt")
	if err != nil {
		return
	}
	banner := string(content)
	tpl, err := template.New("banner").Parse(banner)
	if err != nil {
		return
	}
	var result strings.Builder
	if err := tpl.Execute(&result, data); err != nil {
		return
	}
	// 打印Banner内容
	_, _ = fmt.Fprintln(writer, strings.TrimRight(result.String(), "\n"))
}
