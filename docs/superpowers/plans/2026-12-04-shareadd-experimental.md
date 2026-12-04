# ShareAdd experimental implementation plan

## Data integrity and privacy

- Cover case-sensitive link identity, draft preservation and bounded image input with focused regression checks.
- Keep the existing package and backup schema for the upgrade variant. Build a second variant with a separate package for side-by-side review.
- Fix Android 8 version access and lint. Keep the import journal and verify image and record preservation through an actual Android upgrade and restore.

## Everyday workflows

- Make saved places searchable immediately. Keep navigation visible and give each destination predictable Back behavior.
- Simplify place editing and invitations. Show validation inline, protect an existing draft, and confirm the scope of bulk sharing or category removal.
- Make attachment and saved-event decisions explicit. Keep privacy controls and backup contents visible.

## Verification

- Run unit checks, lint, build both local variants, and compare the release APK with the experimental UI.
- Use disposable synthetic records and a disposable signing key for upgrade verification when the release signing key is unavailable.
- Record verification and gaps in the local handover. Do not publish.
