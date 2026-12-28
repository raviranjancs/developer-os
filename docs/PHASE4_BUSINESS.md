# Phase 4 — Business Portfolio

User-approved DB tables; no auth change. One business portfolio per user
(no premium limit invented), fully separate from the developer portfolio.

## Data model (V20, ddl-auto creates; idempotent manual DDL included)
- `business_portfolios` — owner unique, slug unique, name/tagline/about,
  email/phone/whatsapp(digits)/address, Google-Maps-embed URL only,
  hours JSON `[{day,time}]`, sections JSON `[{key,visible}]` ordered,
  published snapshot JSON + publishedAt.
- `business_services` (title/description/priceText), `business_products`
  (name/description/price+currency default INR/imageUrl), `business_gallery`
  (imageUrl/caption), `business_testimonials` (author/role/quote/rating 1–5).
  All carry business_id + owner_id + sort_order.
- Enquiries reuse `contact_inquiries` with new `source` column
  (`BUSINESS` vs `PORTFOLIO`), owner = business owner, shown labelled
  "Business enquiry" in the dashboard inbox. Only sender-provided fields
  stored; IP transient for the shared 5/hour per IP+slug rate limiter.

## API
- Owner (JWT): `GET/POST/PUT/DELETE /api/v1/me/business`, `publish`,
  `unpublish`, child CRUD `/services|products|gallery|testimonials[/{id}]`,
  `PUT /reorder/{kind}` (id list; foreign ids ignored).
- Public: `GET /api/v1/public/b/{slug}` (published snapshot only, else 404),
  `POST /api/v1/public/b/{slug}/enquiry` (rate-limited),
  `GET /api/v1/public/sitemap-businesses`.
- Slug slugified from name if blank, ≥3 chars, reserved words rejected,
  unique across users. Image URLs http(s) only.

## UI
- Dashboard single menu → Business → "Create Business Portfolio"
  (`/dashboard/business`): profile fields, hours editor, section
  show/hide + up/down reorder, draft/publish/unpublish, save & re-publish,
  live preview link, child list editors with add/delete/reorder.
  Editing a child after publish needs re-publish (snapshot model, same
  as developer portfolio) — the Save button says so.
- Public `/b/{slug}`: full-width `px-6 lg:px-12`, hero with WhatsApp/
  email/phone, sections in owner order, empty/hidden sections omitted,
  product prices formatted, gallery, testimonials with stars, hours,
  map embed + Google Maps link, enquiry form with honest privacy note,
  floating WhatsApp button (wa.me), SEO metadata + canonical, sitemap
  entry, light/dark via theme tokens, mobile responsive, no overflow.
  Frame headers already allow SAMEORIGIN for `/b/*` (Phase 3 fix).

## Verification
- Backend: 250 tests pass (5 new `BusinessPortfolioServiceTest`: slug +
  one-per-user, cross-user isolation, publish snapshot frozen/unpublish
  404, enquiry → owner inbox labelled BUSINESS with no IP stored,
  validation: reserved slug/negative price/javascript: image URL).
- Web: typecheck clean, `next build` passed (`/b/[slug]`,
  `/dashboard/business` routes present).

## Live check after deploy (parent)
Create business on shilptest → add service/product/gallery/testimonial →
publish → `/b/{slug}` renders, WhatsApp button, enquiry → inbox labelled
Business. Then stop for user testing.
