package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"os"

	gateway "github.com/lambda-orm/data-gateway/packages/client-go"

	"lab/countries/domain"
)

// A script of λORM: its statements run in the gateway, in one transaction. All of them are written, or none.
const insertAndRename = `
	orm.execute("Countries.insert().include(p => p.states)", country);
	orm.execute("Countries.updateAll(p => ({ name: name })).filter(p => p.iso3 == iso3)", { name: "Argentina!", iso3: country.iso3 });
	orm.execute("Countries.filter(p => p.iso3 == iso3).include(p => p.states)", { iso3: country.iso3 })
`

// a script that fails after it wrote: nothing of it stays
const insertAndFail = `
	orm.execute("Countries.insert()", country);
	throw { status: 422, message: "something went wrong after the insert" }
`

func main() {
	ctx := context.Background()
	client, err := gateway.Connect(ctx, "http://localhost:9291/lab", gateway.WithAPIKey(os.Getenv("LAB_API_KEY")))
	if err != nil {
		log.Fatal(err)
	}
	defer client.Close()

	country := domain.Country{Name: "Argentina", Iso3: "ARG", States: []domain.State{{Id: 1, Name: "Bs As"}, {Id: 2, Name: "Cordoba"}}}
	// the value of a script is the one of its last statement
	committed, err := gateway.ExecuteScriptInto[[]domain.Country](ctx, client, insertAndRename, map[string]any{"country": country}, nil)
	if err != nil {
		log.Fatal(err)
	}
	text, _ := json.Marshal(committed)
	fmt.Printf("committed: %s\n", text)

	_, err = client.ExecuteScript(ctx, insertAndFail, map[string]any{"country": domain.Country{Name: "Brazil", Iso3: "BRA"}}, nil)
	var failed *gateway.Error
	if errors.As(err, &failed) {
		fmt.Printf("rolled back: %d %s\n", failed.Status, failed.Message)
	}
	bra, err := gateway.ExecuteInto[[]domain.Country](ctx, client, "Countries.filter(p => p.iso3 == 'BRA')", nil, nil)
	if err != nil {
		log.Fatal(err)
	}
	fmt.Printf("Brazil is there: %t\n", len(bra) > 0)

	// delete everything, in one script too
	if _, err := client.ExecuteScript(ctx, `orm.execute("States.deleteAll()"); orm.execute("Countries.deleteAll()")`, nil, nil); err != nil {
		log.Fatal(err)
	}
}
