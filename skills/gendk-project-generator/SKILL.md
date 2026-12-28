---
name: gendk-project-generator
description: Step-by-step interactive project generator for the bundled Dingkai/GendK templates, including web services, data reporting, segment services, webhooks, SSO, and Nginx configurations. Use when the user wants to scaffold or generate one of these projects offline.
---

# GendK Project Generator

Generate projects with the bundled generator runtime. Everything under this skill works offline with Node.js 18 or newer. Do not install npm packages or call a remote service.

Set `SKILL_DIR` to the absolute directory containing this `SKILL.md`, and run commands from the user's workspace.

## Interaction Rules

Follow these rules for the entire conversation:

- Guide the user through **exactly one field per turn**. Never list several remaining fields, dump a form schema, show raw JSON, or say “please fill in these fields”.
- Call `next` before every question, render only the returned `step`, wait for the answer, write it to the temporary values JSON, and call `next` again.
- Every step must use the Agent's interactive question/form tool when one exists and can display all required choices. If its option limit would hide choices, show the complete numbered list in chat and wait. Never truncate a list. Use a single-choice picker for `select` and a multi-select checkbox picker for `checkbox` when they fit.
- For `select` and `checkbox`, put the step's `options` into the picker so the user chooses from visible options. Never ask the user to type raw option values, JSON arrays, comma-separated values, or numeric indexes.
- For `checkbox`, pre-select `defaultValue`. If the Agent tool cannot multi-select, use selectable yes/no rounds or split options into selectable groups and accumulate the answers. Do not fall back to asking the user to type option names.
- If the environment has no structured question tool at all, ask only the current step in chat as a numbered choice list and wait for one answer. Still never batch fields or ask for raw internal values.
- For `text`, `password`, `textarea`, and `file`, ask only the single current question. Tell the user they may instead provide a configuration file, requirements document, or pasted text. If they do, read it locally, extract every matching field value, merge those values, and call `next` again instead of asking for information already in the document.
- Never invent credentials, secrets, certificates, private keys, or public endpoints. Do not repeat sensitive values back to the user.
- Never ask the user to edit JSON. The Agent owns the temporary partial values file.

## Workflow

1. Resolve the template. If the user has not selected a group or template, call:

   ```bash
   node "$SKILL_DIR/scripts/generate.mjs" groups --json
   ```

   The first user-facing message must list **every group** returned, including its template count and description, as a numbered list. Never truncate the catalogue or show only as many groups as a choice tool happens to accept. If the interactive tool supports all returned groups as options, use it and still include every group name in the question. Otherwise show the complete numbered list in chat and wait for one group choice.

   After the group is chosen, call:

   ```bash
   node "$SKILL_DIR/scripts/generate.mjs" list --group "<分组>" --json
   ```

   List every template in that group and ask the user to choose one using the same complete-list rule. If the user's request already names a template or leaves exactly one unambiguous choice, skip the selection questions. Read `$SKILL_DIR/references/templates/<fileName>/README.md` before proceeding.

2. Extract any values already present in the user's request or in documents they provided, and save them as partial JSON outside the skill directory. Run `describe <fileName> --json` only when needed to map labels to exact option values.

3. Repeat the single-step loop:

   ```bash
   node "$SKILL_DIR/scripts/generate.mjs" next <fileName> --values <partial-values.json> --json
   ```

   Omit `--values` before any answer exists. The response has one of two forms:
   - `done: true`: every required field is ready and the project can be generated.
   - `done: false` with one `step`: ask only this step using the Agent's interactive question UI.

   Map the current step as follows:
   - `select`: call a single-choice question with `step.options`, keeping the default or recommended choice first. Persist the chosen option's `value`.
   - `checkbox`: call a multi-select question with `step.options` and `defaultValue` pre-selected. If `allowEmpty` is true, allow an empty selection. Persist an array of chosen option `value`s, including `[]` when none are selected.
   - `text`, `password`, `textarea`, `file`: ask one free-form question using `step.prompt` and `step.tips`. Accept a document instead when offered. Persist the single value (or local file path for `file`).
   - `sso-environments`: do not ask the user to fill the whole object at once. Read `$SKILL_DIR/references/sso-environments.md` and the matching provider document under `references/templates/dk_sso/docs/`. Guide one environment at a time: use single-choice pickers from `step.itemControls` for provider, protocol, metrics, authorization mode, and username attribute; ask only the provider-specific required values one at a time or extract them from a supplied document. Store the completed environments array as `SSOEnvironments`, then resume `next`.

   After each user answer, merge it into the partial values JSON, including default values and empty checkbox arrays, and call `next` again. Do not ask the next field in the same turn.

4. When `next` returns `done: true`, generate the project ZIP:

   ```bash
   node "$SKILL_DIR/scripts/generate.mjs" generate <fileName> --values <values.json> --output <project.zip>
   ```

   If generation fails, explain the reported field error, ask only for the needed correction, update the partial values JSON, and retry.

5. After `generate` succeeds, **always ask the user what to do with the generated ZIP before ending the turn**. Use a single-choice picker with these three choices and no preselected extraction target:
   - `解压到当前项目路径` — show the actual absolute path of the current project workspace in the option label.
   - `解压到指定目录` — the user will provide the destination path after choosing this option.
   - `不解压，仅保留 ZIP` — leave the ZIP where it is and do not extract it.

   This question is the only remaining question in that turn. Never assume a destination, silently extract the ZIP, or finish after reporting only the ZIP path.

6. Act on the answer to step 5:
   - For `解压到当前项目路径`, extract into the absolute current project workspace path shown in the option.
   - For `解压到指定目录`, ask for the destination directory as the next single question, resolve it to an absolute path, then extract there.
   - For `不解压，仅保留 ZIP`, skip extraction and report the absolute ZIP path.

   Create the destination directory when needed and extract with an available archive tool without flattening the archive. Before writing, check for existing files that would be overwritten; if an extraction would overwrite files, stop and ask the user whether to replace them or choose another directory. After extracting, verify the generated files exist and report both the absolute ZIP path and the actual extracted project directory path.

## Command Reference

- `groups [--json]` returns every template group with description and template count.
- `list [--group <group>] [--json]` lists all groups and templates, or only the templates in the selected group.
- `describe <fileName|name> [--json]` shows the full field schema, option values, defaults, conditions, and validators for mapping documents and labels.
- `next <fileName|name> [--values <file|->] [--json]` returns exactly one current step with selection options, or `done: true`.
- `generate <fileName|name> --values <file|-> [--output <file.zip|directory>] [--json]` generates a project ZIP.
- `form` is a diagnostic command that returns the whole form state. Do not use it for user interaction.
- `--help` prints usage details.

The rule file name and display name are both accepted where a template is expected. Prefer the stable rule file name, such as `dk_go_web` or `dk_sso`.
