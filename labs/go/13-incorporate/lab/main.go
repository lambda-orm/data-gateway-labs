package main

import (
	"context"
	"encoding/json"
	"fmt"
	"log"
	"os"
	"strings"

	gateway "github.com/lambda-orm/data-gateway/packages/client-go"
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

	text, err := os.ReadFile("countries.json")
	if err != nil {
		log.Fatal(err)
	}
	var data any
	if err := json.Unmarshal(text, &data); err != nil {
		log.Fatal(err)
	}
	request := admin.CommandRequest{Data: data, Name: "Countries"}

	// what incorporate would do: the diff of the lambdaORM.yaml, the rows of each entity and the sentences of its push
	preview, err := client.Preview(ctx, "lab", "incorporate", request)
	if err != nil {
		log.Fatal(err)
	}
	var rows struct {
		Rows map[string]int `json:"rows"`
	}
	_ = json.Unmarshal(preview.Raw, &rows)
	fmt.Printf("rows: %v\n", rows.Rows)

	// incorporate: the entities of the data in the schema, their tables and the data
	job, err := client.Command(ctx, "lab", "incorporate", request, admin.RunRequest{})
	if err != nil {
		log.Fatal(err)
	}
	var result struct {
		Results []struct {
			Description string `json:"description"`
		} `json:"results"`
	}
	_ = json.Unmarshal(job.Result, &result)
	var done []string
	for _, r := range result.Results {
		done = append(done, r.Description)
	}
	fmt.Printf("incorporate: %s\n", strings.Join(done, "; "))
	schema, err := os.ReadFile("lambdaORM.yaml")
	if err != nil {
		log.Fatal(err)
	}
	fmt.Println(strings.Join(strings.Split(string(schema), "\n")[:12], "\n"))

	// the data is there, with its relations
	gw, err := gateway.Connect(ctx, "http://localhost:9291/lab", gateway.WithAPIKey(os.Getenv("LAB_API_KEY")))
	if err != nil {
		log.Fatal(err)
	}
	defer gw.Close()
	argentina, err := gw.Execute(ctx, "Countries.include(p => [p.region, p.timezones]).filter(p => p.name == name)", map[string]any{"name": "Argentina"}, nil)
	if err != nil {
		log.Fatal(err)
	}
	shown, _ := json.MarshalIndent(argentina, "", "  ")
	fmt.Println(string(shown))
}
