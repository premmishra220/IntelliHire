# IntelliHire — Agent & GitHub Automation Rules

## Project Details
- **Project Name:** IntelliHire
- **GitHub Username:** `premmishra220`
- **GitHub Repository:** `https://github.com/premmishra220/IntelliHire`
- **Local Project Path:** `E:\IntelliHire`
- **Main Branch:** `main`
- **Backend:** Spring Boot, Java 21, Maven (`E:\IntelliHire\backend`)
- **Database:** MySQL
- **AI Integration:** Spring AI + Ollama
- **Note:** Frontend and AI documentation may be added later.

---

## Project Development Rules
- Inspect relevant existing files and understand the current implementation before making changes.
- Follow the existing IntelliHire layered architecture (`entity`, `repository`, `service`, `controller`, `dto`, `exception`, `config`) and coding conventions.
- Do not unnecessarily rewrite working modules or break existing APIs/DTOs.
- Keep deterministic Java matching and AI-powered semantic matching cleanly separated unless explicitly asked otherwise.
- Do not modify unrelated files.

---

## Automatic GitHub Workflow

Whenever a coding task (create, modify, fix, or complete a feature) is finished, automatically complete the full GitHub workflow without waiting for a manual push request:

1. **Complete Code Changes:** Finish the requested implementation cleanly.
2. **Build & Test:** Run the relevant Maven build and tests (`mvn -f backend/pom.xml test` / `compile`) and fix any compilation errors or test failures before proceeding.
3. **Review Changes:** Inspect modified and untracked files with `git status` and `git diff`.
4. **Secret & Sensitive Data Check:** Verify changes contain no hardcoded passwords, API keys, tokens, database credentials, personal information, or sensitive files.
5. **Enforce Ignored / Excluded Paths:** Never commit `.env` files, `application-local.*`, local secrets, uploaded resumes (`uploads/`, `uploaded-resumes/`, `resumes/`, `*.pdf`, `*.docx`), generated build artifacts (`target/`, `node_modules/`, `dist/`, `build/`), or the `notes/` folder.
6. **Stage Selectively:** Stage only relevant project files for the completed task.
7. **Conventional Commit:** Create a single meaningful commit following Conventional Commits style:
   - `feat: ...` (e.g., `feat: add resume upload functionality`, `feat: implement AI resume analysis`, `feat: add job matching API`)
   - `fix: ...` (e.g., `fix: resolve resume parsing error`)
   - `refactor: ...` (e.g., `refactor: improve matching service`)
   - `test: ...` / `chore: ...` / `docs: ...`
8. **Commit & Push:** Commit the staged changes and push to `origin main` automatically.

---

## Mandatory Guardrails
- Do not ask for confirmation for routine, successful feature commits and pushes.
- Do not push incomplete, uncompiled, or failing code.
- Never commit passwords, API keys, tokens, database credentials, or private data.
- Never commit or upload the `notes/` folder.
- Never delete existing Git history, never use `git push --force`, and never overwrite or discard existing user work.
- Never commit unrelated changes, and avoid creating separate commits per individual file—make one meaningful commit per completed coding task.
- **Stop instead of pushing** if tests fail, secrets/credentials are detected in the changes, or a Git merge/rebase conflict occurs—report the issue clearly.
- If GitHub authentication or terminal permission is required, ask the user once to enable it and never claim a push succeeded unless verified from command output.
