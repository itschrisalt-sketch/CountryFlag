# CountryFlag

Paper plugin that detects each player's country (from their IP, via ip-api.com) and exposes the matching
[Nexo](https://nexomc.com) flag glyph through PlaceholderAPI, so TAB can show it next to names.

| Placeholder | Result |
|---|---|
| `%countryflag_glyph%` | Nexo glyph of the player's flag (`%nexo_flag_<code>%`) |
| `%countryflag_code%` | ISO code, e.g. `PH` |
| `%countryflag_name%` | Country name, e.g. `Philippines` |

Commands (`countryflag.admin`): `/countryflag reload`, `set <player> <CC>`, `reset <player>`, `info [player]`.

Requires Paper 1.21+, PlaceholderAPI and Nexo (with the `flag_<code>` glyphs). Build: `mvn package` (Java 21), or let GitHub Actions do it.
Only UUID -> country code is stored (`data.yml`), never IP addresses.
