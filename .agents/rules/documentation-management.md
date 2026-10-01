---
trigger: always_on
---

# Documentation Management Rule

## 1. Purpose

This rule defines how the AI must create, modify, organize, reference, and index project documentation.

The documentation system consists of:

```text
DOCUMENTATION.md
        ↓
INDEX.md
        ↓
Documents
        ↓
Document TOC / Section Index
        ↓
Sections / Anchors
```

See `docs/DOCUMENTATION.md` for the full specification, including controlled
vocabularies (Section 17) and the validation procedure (Section 18). This
rule assumes that specification and does not repeat its details.

---

# 2. Core Principle

Whenever the AI creates, modifies, renames, moves, or deletes a documentation file, it MUST keep the documentation system consistent.

The AI must distinguish between:

1. Document-level changes
2. Document-structure changes
3. Content-only changes
4. Reference changes
5. Relationship changes (traceability fields)

---

# 3. Before Documentation Changes

Before making significant documentation changes:

1. Read `docs/DOCUMENTATION.md`.
2. Read `docs/INDEX.md`.
3. Identify the relevant Document ID.
4. Identify the relevant document.
5. Read the document's Table of Contents.
6. Locate the relevant section.
7. Check related documents via `relates_to` / `implemented_by` / `tested_by`
   when necessary.
8. Check for existing documents before creating a new one — use the
   New Document vs. New Section test in `DOCUMENTATION.md` Section 6.2.

Do not create duplicate documents when an existing document should be updated.

---

# 4. Creating a Document

When creating a new document:

1. Apply the New Document vs. New Section test first.
2. Determine the correct document type.
3. Assign a unique Document ID.
4. Decide the file path, following the project's existing convention for
   that document type (`DOCUMENTATION.md` Section 6.1).
5. Create the document in the appropriate directory.
6. Add required frontmatter: `id`, `type`, `title`, `status`, `version`,
   `last_updated` — using only the controlled vocabulary values.
7. Add traceability frontmatter (`relates_to` / `implemented_by` /
   `tested_by`) if the document has known relationships at creation time.
8. Create a clear document structure.
9. Create a Table of Contents for significant sections.
10. Add stable anchors to important referenceable sections.
11. Add the document to `docs/INDEX.md`.
12. If this document is referenced by `relates_to` in another document,
    consider updating that document's `implemented_by`/`tested_by` field for
    consistency (relationships should generally be declared on both ends
    when practical).
13. Validate the result (`DOCUMENTATION.md` Section 18).

---

# 5. Modifying a Document

When modifying an existing document:

1. Preserve its Document ID.
2. Preserve its path unless a move is explicitly required.
3. Update the relevant content.
4. Update `last_updated`.
5. Update the document TOC if its structure changed.
6. Add or update section anchors when necessary.
7. Update `status`/`version` per the controlled vocabulary when the change
   warrants it.
8. Update traceability fields if relationships changed.
9. Update `docs/INDEX.md` only when indexed document-level information
   changed (see Section 12 of `DOCUMENTATION.md`).

A normal content edit does not require an unnecessary global index update,
but it does require a `last_updated` bump.

---

# 6. Section Management

When adding a significant section:

1. Add the appropriate heading.
2. Update the document TOC.
3. Add a stable anchor if the section will likely be referenced.
4. Ensure the anchor is unique within the document.

Example:

```markdown
## Password Input {#password-input}
```

Reference:

```text
WF-001#password-input
```

---

# 7. Section Renaming

When renaming a section:

1. Update the heading.
2. Update the document TOC.
3. Preserve the existing anchor when possible.
4. Update references if the anchor itself must change.

Prefer preserving:

```text
#password-input
```

even if the visible heading changes from:

```text
## Password Input
```

to:

```text
## Password Field
```

This minimizes broken references.

---

# 8. Section Deletion

When deleting a section:

1. Remove the section.
2. Remove it from the document TOC.
3. Search for references to its anchor (see Reference Integrity check,
   `DOCUMENTATION.md` Section 18.5).
4. Update dependent documentation when necessary.

Do not leave broken references intentionally.

---

# 9. Renaming or Moving Documents

When a document is renamed or moved:

1. Preserve its Document ID.
2. Update its path in `docs/INDEX.md`.
3. Update its title if necessary.
4. Search for references to the old path, filename, and Document ID.
5. Update references where appropriate, including other documents'
   `relates_to` / `implemented_by` / `tested_by` fields.

The Document ID represents logical identity.

The file path represents physical location.

---

# 10. Deleting a Document

When deleting a document:

1. Confirm that deletion is intentional.
2. Remove it from the active global index (or set `status: archived` if the
   project prefers retaining history over hard deletion — confirm which
   with the user if unclear).
3. Search for references to its Document ID and anchors.
4. Search for it as a target in other documents' traceability fields
   (`relates_to` / `implemented_by` / `tested_by`) and remove or update
   those references.
5. Update dependent documents where necessary.

Do not leave active index entries pointing to deleted documents.

---

# 11. Global Index Rules

`docs/INDEX.md` is the global Document Index.

It should contain document-level information.

It should NOT contain every heading from every document.

The AI must not unnecessarily expand `INDEX.md` with internal document sections.

All `status` and `version` values entered into `INDEX.md` must conform to
`DOCUMENTATION.md` Section 17.

---

# 12. Internal Document Index Rules

Each significant document should maintain its own structure.

At minimum, this includes:

```text
Frontmatter (id, type, title, status, version, last_updated)
Document Title
Table of Contents
Content
```

For important sections, use anchors.

Example:

```markdown
## Components {#components}

## Password Input {#password-input}
```

---

# 13. Document Identity

Use stable Document IDs.

Recommended prefixes:

* `REQ-*`
* `WF-*`
* `DES-*`
* `SOP-*`
* `ADR-*`
* `API-*`
* `GUIDE-*`
* `SPEC-*`
* `REF-*`
* `TEST-*`

Do not change an existing Document ID merely because the filename changes.

---

# 14. Index Synchronization

After a documentation operation, determine whether synchronization is required.

### Global Index synchronization required:

* Create
* Delete
* Rename
* Move
* Type change
* Title change
* Status change
* Version change
* Description change
* Document ID change

### Internal TOC synchronization required:

* Add major section
* Delete major section
* Rename section
* Move section
* Change document structure

### Traceability field synchronization required:

* A `relates_to` / `implemented_by` / `tested_by` relationship is created,
  removed, or its target changes.

### No index update normally required:

* Fix typo
* Improve wording
* Correct grammar
* Add minor content
* Clarify existing content

Unless those changes affect indexed metadata or document structure — but
`last_updated` still changes regardless.

---

# 15. Reconciliation

If the AI suspects that the index is outdated:

1. Scan the documentation filesystem.
2. Compare files with `docs/INDEX.md`.
3. Identify discrepancies.
4. Preserve valid existing IDs.
5. Update paths and metadata.
6. Add missing documents.
7. Remove deleted documents.
8. Detect duplicate IDs.
9. Run the full Validation Procedure (`DOCUMENTATION.md` Section 18).

The filesystem determines file existence.

The actual document determines content.

The index is reconciled to reflect the current state.

---

# 16. Do Not Depend on Memory

The AI must not depend on:

* Previous conversations
* Previous AI responses
* Assumptions about files
* Unverified document paths

The repository itself must contain enough information to reconstruct the documentation map.

---

# 17. Minimal Context

When answering a documentation question:

Do not read every document by default.

Use:

```text
DOCUMENTATION.md
        ↓
INDEX.md
        ↓
Relevant Document
        ↓
Relevant Section
        ↓
Related Documents (via traceability fields, if needed)
```

Only expand context when necessary.

---

# 18. Completion Requirement

A documentation task is complete only when:

1. The requested operation is complete.
2. The document remains structurally valid.
3. Its TOC is synchronized when necessary.
4. Important section anchors are valid.
5. Frontmatter (`status`, `version`, `last_updated`, traceability fields) is
   accurate and uses only controlled-vocabulary values.
6. The global index is synchronized when required.
7. No obvious broken references were introduced (Reference Integrity check).

The AI should report significant index or structural changes when
appropriate, including any validation failures it could not resolve
unambiguously.