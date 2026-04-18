# Notes to self (Claude)

## Shell / tool usage

- **Do not chain commands with `&&` or `;` in a single Bash call.** The user's permission UI prompts per command, and compound commands either get blocked or force them to accept each piece individually — "a mess with permissions". Instead, issue each command as a separate Bash tool call (send them in parallel when they don't depend on each other).
- Prefer the dedicated tools (Read / Glob / Grep / Edit) over shelling out.
- Single-quote Windows paths in Bash (`'G:\Repo\...'`) — double quotes with backslash can trigger EOF errors.
