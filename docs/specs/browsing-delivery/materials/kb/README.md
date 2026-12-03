# kb/ — read-only snapshots of the rules authority

The authority for these documents is the knowledge base, not this folder:

- `promise-vs-reality.md` ← `~/.agents/knowledge/ecommerce/delivery/transit-time/promise-vs-reality.md`
- `product-detail-presentation.md` ← `~/.agents/knowledge/ecommerce/catalog/presentation/product-detail-presentation.md`

Why copies exist: the spec folder is committed, the knowledge base is not, and the board serves only
paths inside the repository root (a symlink is rejected with `path_outside_root`).

Rule: **never edit these files here.** Cite the knowledge-base path in the spec and refresh on demand:

```bash
cp ~/.agents/knowledge/ecommerce/delivery/transit-time/promise-vs-reality.md \
   ~/.agents/knowledge/ecommerce/catalog/presentation/product-detail-presentation.md \
   docs/specs/browsing-delivery/materials/kb/
```

Snapshotted: 2026-12-03.
