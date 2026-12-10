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
	// the administration of the gateway (its management port): a session with the API key of the .env
	client, err := admin.New("http://localhost:9292")
	if err != nil {
		log.Fatal(err)
	}
	if _, err := client.Login(ctx, admin.APIKey(os.Getenv("LAB_API_KEY"), ""), admin.ClientInfo{App: "lab"}); err != nil {
		log.Fatal(err)
	}
	defer client.Logout(ctx)

	// what λORM reads of the databases of the stage: by table, its columns (with their type), keys and relations
	structure, err := client.Structure(ctx, "lab", "", "")
	if err != nil {
		log.Fatal(err)
	}
	var read struct {
		Mappings []struct {
			Entities []struct {
				Name string `json:"name"`
			} `json:"entities"`
		} `json:"mappings"`
	}
	if err := json.Unmarshal(structure, &read); err != nil {
		log.Fatal(err)
	}
	mappings, _ := json.MarshalIndent(json.RawMessage(structure), "", "  ")
	if err := os.WriteFile("mappings.json", mappings, 0o644); err != nil {
		log.Fatal(err)
	}
	var tables []string
	for _, entity := range read.Mappings[0].Entities {
		tables = append(tables, entity.Name)
	}
	fmt.Printf("tables read: %s\n", strings.Join(tables, ", "))

	// the differences between the databases and the schema (fetch), as a job
	job, err := client.Command(ctx, "lab", "fetch", admin.CommandRequest{}, admin.RunRequest{})
	if err != nil {
		log.Fatal(err)
	}
	var fetched []struct {
		Entities []struct {
			Name        string   `json:"name"`
			Differences []string `json:"differences"`
		} `json:"entities"`
	}
	if err := json.Unmarshal(job.Result, &fetched); err != nil {
		log.Fatal(err)
	}
	for _, mapping := range fetched {
		for _, entity := range mapping.Entities {
			fmt.Printf("%s: %s\n", entity.Name, strings.Join(entity.Differences, ", "))
		}
	}
}
