# Tax tables

One file per year (`2026.json`, `2027.json`, …) with the federal withholding figures the pay estimate uses.

- **Bundled:** every file here ships inside the app.
- **Downloaded:** installed copies also fetch `<year>.json` from this folder on the `main` branch, so adding
  next year's file updates everyone without a new release. (It only happens while "Check for updates" is on.)
- **Missing year:** the app carries the latest file forward for inflation (about 2.7% a year) and says so
  in the breakdown, until the real file is added.

## Adding a year

The IRS publishes the next year's figures each October or November in a Revenue Procedure
("inflation adjustments"). Copy the previous file and update:

- `year`, `source`
- `standardDeduction` and `bracketTops` for each filing status (the top of the 10%, 12%, 22%, 24%,
  32% and 35% brackets; income above the last top is taxed at the last rate)
- `socialSecurity` / `medicare` only if the employee rates change (rare)

The app rejects a file that doesn't check out (rates must rise, one bracket top per rate but the last,
amounts in sensible ranges) and keeps using what it had. The unit tests check every file here too.
