# Claude Code skills

## Ours

- `api-design`: HTTP API rules from Google's API design guide (AIPs) plus
  RFC 9457 error bodies, and where this repo overrides the vendored skills.
  Edit it like code, in the same PR as the convention change it describes.

Instructions Claude Code loads when a task matches. Treat them like code: read
every file before adding or updating one.

## Vendored (copied unchanged)

From [github/awesome-copilot](https://github.com/github/awesome-copilot) (MIT),
maintained by GitHub; these skills by Julien Dubois. Vetted 2026-12-20: all
files read, no shell commands or downloads, links only to official docs.

| Skill | Upstream commit |
| --- | --- |
| `java-springboot` | [`f65ff39`](https://github.com/github/awesome-copilot/tree/f65ff3955a6bc1c1396b791308d9464f208b8ac9/skills/java-springboot) |
| `spring-boot-testing` | [`942a83b`](https://github.com/github/awesome-copilot/tree/942a83b0a0802937e2b7d3f681d1eedaa73e0c72/skills/spring-boot-testing) |

Don't edit these. To update: diff upstream against the commit above, read the
changes, copy them over, and bump the commit here. Where this repo does things
differently (JdbcClient not JPA, BookingRules not Bean Validation, Gradle not
Maven), the repo's own `api-design` skill says so.
