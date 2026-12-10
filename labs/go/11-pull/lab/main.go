package main

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"os"
	"strings"

	"github.com/lambda-orm/data-gateway/packages/client-go/admin"
)

func main() {
	ctx := context.Background()
	client, err := admin.New("http://localhost:9292")
	if err != nil {
		log.Fatal(err)
	}
	if _, err := client.Login(ctx, admin.APIKey(os.Getenv("LAB_API_KEY"), ""), admin.ClientInfo{App: "lab"}); err != nil {
		log.Fatal(err)
	}
	defer client.Logout(ctx)

	// what pull would write in the lambdaORM.yaml: its diff
	preview, err := client.Preview(ctx, "lab", "pull", admin.CommandRequest{})
	if err != nil {
		log.Fatal(err)
	}
	var diff struct {
		Diff struct {
			Added   int `json:"added"`
			Removed int `json:"removed"`
		} `json:"diff"`
	}
	_ = json.Unmarshal(preview.Raw, &diff)
	fmt.Printf("pull will change the lambdaORM.yaml: +%d -%d lines\n", diff.Diff.Added, diff.Diff.Removed)

	// pull: the entities of the tables in the schema (the gateway writes the lambdaORM.yaml, a volume of this folder)
	job, err := client.Command(ctx, "lab", "pull", admin.CommandRequest{}, admin.RunRequest{})
	if err != nil {
		log.Fatal(err)
	}
	fmt.Printf("pulled: %s\n", job.Result)
	text, err := os.ReadFile("lambdaORM.yaml")
	if err != nil {
		log.Fatal(err)
	}
	lines := strings.Split(string(text), "\n")
	fmt.Println(strings.Join(lines[:12], "\n"))

	// now the databases and the schema are the same
	fetch, err := client.Command(ctx, "lab", "fetch", admin.CommandRequest{}, admin.RunRequest{})
	if err != nil {
		log.Fatal(err)
	}
	var fetched []struct {
		Entities []json.RawMessage `json:"entities"`
	}
	_ = json.Unmarshal(fetch.Result, &fetched)
	differences := 0
	for _, mapping := range fetched {
		differences += len(mapping.Entities)
	}
	fmt.Printf("differences after pull: %d\n", differences)
}
