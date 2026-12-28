---
name: gendk-project-generator
description: Interactively generate a project from the bundled Dingkai/GendK templates, including web services, data reporting, segment services, webhooks, SSO, and Nginx configurations. Use when the user wants to scaffold or generate one of these projects offline.
---

# GendK Project Generator

Generate projects with the bundled generator runtime. Everything under this skill is local and works offline with Node.js 18 or newer. Do not install npm packages or call a remote service.

Set `SKILL_DIR` to the absolute directory containing this `SKILL.md`, and run commands from the user's workspace.

## Workflow

1. List templates when the user has not selected one:

   ```bash
   node "$SKILL_DIR/scripts/generate.mjs" list --json
   ```

   Present the available groups and templates to the user in their language, then ask them to choose. If exactly one template is unambiguous, continue with it.

2. Inspect the selected template before collecting values:

   ```bash
   node "$SKILL_DIR/scripts/generate.mjs" describe <fileName> --json
   ```

   Read `$SKILL_DIR/references/templates/<fileName>/README.md` for behavior and generated project details. For the `dk_sso` template, also read `$SKILL_DIR/references/sso-environments.md`, then read only the provider document under `references/templates/dk_sso/docs/` that matches the user's chosen provider and protocol.

3. Interact with the user to collect the fields required for the selected template. Describe defaults for select and checkbox fields and let the user accept or change them. Never invent credentials, secrets, certificates, private keys, or public endpoints. Ask for missing required values instead of guessing. Avoid repeating sensitive values that the user supplies.

4. Write the raw field values to a temporary JSON file outside the skill directory. Use the field keys returned by `describe`:
   - Use strings for text, password, and textarea fields.
   - Use one option value for select fields and an array of option values for checkbox fields.
   - Use a local file path string for file fields.
   - Use an array of environment objects for `SSOEnvironments`. The CLI fills the optional defaults described in `references/sso-environments.md`.

5. Generate the project ZIP:

   ```bash
   node "$SKILL_DIR/scripts/generate.mjs" generate <fileName> --values <values.json> --output <project.zip>
   ```

   The command validates the inputs, invokes the bundled WASM generator, and reports the output ZIP path. If generation fails, explain the reported field or configuration error, collect a correction, update the values file, and retry.

6. If the user asked to place the project in a directory, extract the generated ZIP with an archive tool available in the workspace, then verify the extracted files. Report the ZIP path and, when extracted, the project directory path.

## Command Reference

- `list [--json]` lists template groups, display names, rule file names, and reference paths.
- `describe <fileName|name> [--json]` shows fields, requirements, allowed options, defaults, conditional options, validation hints, and the template reference path.
- `generate <fileName|name> --values <file|-> [--output <file.zip|directory>] [--json]` generates a project ZIP. `--values -` reads JSON from standard input.
- `--help` prints usage details.

The rule file name and display name are both accepted where a template is expected. Prefer the stable rule file name, such as `dk_go_web` or `dk_sso`.
