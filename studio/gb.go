package main

import (
	"fmt"
	"strings"
)

func gb(b uint64) string { return strings.Replace(fmt.Sprintf("%.1f", float64(b)/(1<<30)), ".", ",", 1) }
