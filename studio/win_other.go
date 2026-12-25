//go:build !windows

package main

import (
	"os"
	"os/exec"
)

func versteckt(c *exec.Cmd) {}
func öffne(u string)        { exec.Command("xdg-open", u).Start() }
func sticks() []map[string]string {
	if p := os.Getenv("LAGZERO_STICK"); p != "" {
		return []map[string]string{{"id": p, "name": "USB-Stick", "info": "Testordner · " + gb(8<<30) + " GB frei"}}
	}
	return []map[string]string{}
}
