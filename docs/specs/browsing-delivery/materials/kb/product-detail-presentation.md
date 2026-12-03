# Product detail presentation — every element, with its source class

A product detail page (PDP) is the one surface where four publishers all have something to say. This file
keeps them apart: **schema.org** defines the vocabulary, **Google Search** states what it needs for a
merchant listing to be eligible, **Google Merchant Center** states what a feed row must carry, **W3C**
states what must be perceivable and operable. NN/g supplies observational evidence about what shoppers
look for. No row mixes two classes without saying so.

## 1. The element table

Legend for the source class: `S` = `sourced` (published rule/vocabulary/normative text), `P` =
`practitioner` (UX research), `D` = `our decision` (the mapping between an element and the rule is ours).

| Element | schema.org vocabulary (`S`) | Google Merchant listing (`S`) | Merchant Center feed (`S`) | Accessibility hook (`S` text, `D` mapping) | NN/g demand (`P`) |
| --- | --- | --- | --- | --- | --- |
| Product name | `name`, Text — "The name of the item." | **Required** | `title` (length limit: `../quality-management/quality-dimensions.md`) | 1.3.1 structure; heading semantics is `D` | "Descriptive product name" (must-have) |
| Main image | `image`, ImageObject or URL | **Required**; crawlable; "minimum of 50K pixels"; ratios 16x9, 4x3, 1x1 | `image_link` **Required**; "at least 500 x 500 pixels … Enforcement … will begin January 31, 2027" | 1.1.1 "text alternative that serves the equivalent purpose" | "Recognizable image(s)", "Enlarged view" |
| Additional images | `image` repeated | recommended, multiple | `additional_image_link` | 1.1.1 each | "Additional product images (rotated or detailed views…)" |
| Description | `description`, Text | recommended — "strongly recommended" | `description` **Required** (length limit: `../quality-management/quality-dimensions.md`) | 1.3.1 | "Concise and informative product description" |
| Price | `offers.price` (Number) | **Required**, and "merchant listing experiences require a price greater than zero" | `price` **Required** | 1.4.3 contrast for the price text | "Price, including any additional product-specific charges" |
| Currency | `priceCurrency`, "three-letter ISO 4217 format" | **Required** if `price` is given | part of `price` syntax | — | — |
| Availability | `offers.availability`, `ItemAvailability` enumeration | recommended; "Don't specify more than one value" | `availability` **Required** | 4.1.3 if changed dynamically | "Product availability" |
| Condition | `offers.itemCondition` (`NewCondition`/`RefurbishedCondition`/`UsedCondition`) | recommended, one value | `condition` "Required if your product is used or refurbished" | — | — |
| Price validity | `offers.priceValidUntil` (ISO 8601 date) | recommended; "Your listing may not display if the priceValidUntil property indicates a past date." | `sale_price` window is the feed equivalent | — | — |
| Brand | `brand` (Brand or Organization) | recommended, "at most one brand name" | `brand` | — | — |
| Identifier | `sku`, `gtin*`, `mpn` | recommended; "include all applicable global identifiers"; "we don't support the URL form for GTINs" | `gtin`, `mpn` (the `id` floor and all length limits: `../quality-management/quality-dimensions.md`) | — | — |
| Category | `category` (Text or `CategoryCode`) | recommended; GPC via `CategoryCode` + taxonomy URL | `google_product_category` | — | — |
| Variant attributes | `color`, `size`, `material`, `pattern` | recommended | `color`, `size`, `item_group_id` | 3.3.2 labels on selectors | variant selector as "Clear product options … and a way to select them" |
| Variant grouping | `isVariantOf` (`ProductGroup`); `ProductGroup` + `variesBy` + `hasVariant` + `productGroupID` | variant markup is a separate documented feature | `item_group_id` | — | "variations should be presented as selectable attributes on the product detail page" |
| Shipping | `offers.shippingDetails` (`OfferShippingDetails`) | recommended, prefer org-level policy | `shipping` | — | — |
| Returns | `offers.hasMerchantReturnPolicy` (`MerchantReturnPolicy`) | recommended, org-level preferred, offer-level to override | (returns section of the feed spec) | — | — |
| Ratings & reviews | `aggregateRating`, `review` | recommended (separate review-snippet guidelines) | not a feed attribute | — | "Customer or expert ratings or reviews" (nice-to-have) |
| Extra attributes | `additionalProperty` (`PropertyValue`) | — | — | 1.3.1 if the pair is displayed as a table | — |
| Add to basket | — (schema.org has no purchase action) | — | — | 4.1.2 name/role/value; 4.1.3 "status messages can be programmatically determined"; 2.1.1 keyboard | "Clear way to add an item to the cart, and clear feedback when it has been added" |

Sources for the columns, in order:
`[source: https://schema.org/Product — fetched 2026-12-03]`,
`[source: https://schema.org/Offer — fetched 2026-12-03]`,
`[source: https://developers.google.com/search/docs/appearance/structured-data/merchant-listing — fetched 2026-12-03]`,
`[source: https://developers.google.com/search/docs/appearance/structured-data/product-variants — fetched 2026-12-03]`,
`[source: https://support.google.com/merchants/answer/7052112 — fetched 2026-12-03]`,
`[source: https://www.w3.org/TR/WCAG22/ — fetched 2026-12-03]`,
`[source: https://www.nngroup.com/articles/ecommerce-product-pages/ — fetched 2026-12-03]`.

## 2. The schema.org terms used above (vocabulary only — the data model is `../product-data/`)

schema.org publishes terms with definitions and no requirement levels. The full `Product`/`Offer` data model,
including the parts this area does not use (`ProductGroup` typing, identifier schemes, `ProductModel`), is owned by
[`../product-data/`](../product-data/README.md); only the definitions needed to read the table above are repeated here.

| Term | Definition as published |
| --- | --- |
| `Product` | "Any offered product or service. For example: a pair of shoes; a concert ticket; the rental of a car; a haircut; or an episode of a TV show streamed online." |
| `name` | "The name of the item." |
| `sku` | "The Stock Keeping Unit (SKU), i.e. a merchant-specific identifier for a product or service, or the product to which the offer refers." |
| `mpn` | "The Manufacturer Part Number (MPN) of the product, or the product to which the offer refers." |
| `aggregateRating` | "The overall rating, based on a collection of reviews or ratings, of the item." |
| `review` | "A review of the item." |
| `additionalProperty` | "A property-value pair representing an additional characteristic of the entity, e.g. a product feature or another characteristic for which there is no matching property in schema.org." |

[source: https://schema.org/Product — fetched 2026-12-03]

The same page publishes a usage figure — "10M+ Domains … Based on monthly aggregations from Google's web
index. (Google - August 2026)" — which is the only quantitative adoption datum found in this area.

Two guard-rails published on the vocabulary side:

- `additionalProperty` is not a free-form escape hatch: "applications designed to use specific schema.org
  properties … will typically expect such data to be provided using those properties, rather than using the
  generic property/value mechanism" (the elided middle is a list of three example property URLs).
- `Offer.price` and its siblings live on the `Offer`, not on the `Product`; the product carries `offers`
  whose type is demand or `Offer` [source: https://schema.org/Product — fetched 2026-12-03].

`AggregateOffer` exists for the price-range case and carries `lowPrice`, `highPrice` and `offerCount`
("The number of offers for the product."), but merchant listings do not accept it: "Product snippets accept
an Offer or AggregateOffer but merchant listings require an Offer as the merchant has to be the seller of
the product in order to be eligible for merchant listing experiences."
[source: https://developers.google.com/search/docs/appearance/structured-data/merchant-listing — fetched 2026-12-03]
[source: https://schema.org/AggregateOffer — fetched 2026-12-03]

## 3. What Google adds on top of the vocabulary (`sourced`)

Google's requirements are stricter than schema.org's and are the only place where "required" has force:

| Requirement | Verbatim |
| --- | --- |
| single product focus | "Product rich results only support pages that focus on a single product (or multiple variants of the same product)." |
| seller must be the merchant | "Only pages where a shopper can purchase a product are eligible for merchant listing experiences, not pages with links to other sites that sell the product." |
| image quantity/quality | "we recommend providing multiple high-resolution images (minimum of 50K pixels when multiplying width and height) with the following aspect ratios: 16x9, 4x3, and 1x1" |
| image validity | "Image URLs must be crawlable and indexable"; "Images must represent the marked up content." |
| price > 0 | "Unlike product snippets, merchant listing experiences require a price greater than zero." |
| one availability value | "Don't specify more than one value." |
| markup placement | "we recommend putting Product structured data in the initial HTML for best results" |

[source: https://developers.google.com/search/docs/appearance/structured-data/merchant-listing — fetched 2026-12-03]

The published enumeration for availability is closed and short — `BackOrder`, `Discontinued`, `InStock`,
`InStoreOnly`, `LimitedAvailability`, `OnlineOnly`, `OutOfStock`, `PreOrder`, `PreSale`, `SoldOut` — with the
note that "The short names without the URL prefix are also supported". Condition is three values:
`NewCondition`, `RefurbishedCondition`, `UsedCondition`.

## 4. What Merchant Center adds (`sourced`) — presentation-facing rules only

The full feed specification is owned by [`../quality-management/`](../quality-management/README.md) (attribute
limits, content bans) and [`../product-data/`](../product-data/README.md) (attribute-per-attribute model). This area
quotes only the feed rules that constrain **what the page must display**, so that a PDP cannot contradict its own
feed row:

| Rule | Verbatim |
| --- | --- |
| consistency with the page | "Accurately submit the product's price and currency, and match with the price from your landing page, structured data, and at checkout." |
| price visible on the page | "Make sure that your landing page and the checkout pages include the price in the currency of the target country in a place that's straightforward to find." |
| what the shown price includes | "For the US and Canada: Don't include any taxes … in the price"; "For all other countries: Include value added tax (VAT) or Goods and Services Tax (GST) in the price." |
| image floor, dated | "new image size requirements of at least 500 x 500 pixels for all product images. Enforcement of the new requirements will begin January 31, 2027." |
| availability hygiene | "Provide the availability date [availability_date] attribute if you submit preorder [preorder] or backorder [backorder] as the availability value." |

[source: https://support.google.com/merchants/answer/7052112 — fetched 2026-12-03]

The commercial consequence of a mismatch is published too: "Incorrect, inaccurate, or missing product
information can cause disapprovals, limited eligibility, incorrect displays for your products, or other
Issues in Merchant Center."

## 5. What NN/g adds (`practitioner`) — the must-have list

NN/g sorts PDP elements into must-have / nice-to-have / fancy and labels the list itself. Must-have, quoted
in full: "Descriptive product name"; "Recognizable image(s)"; "Enlarged view of image(s)"; "Price, including
any additional product-specific charges"; "Clear product options, such as color and size, and a way to
select them"; "Product availability"; "Clear way to add an item to the cart, and clear feedback when it has
been added"; "Concise and informative product description".
[source: https://www.nngroup.com/articles/ecommerce-product-pages/ — fetched 2026-12-03] (NN/g, 2019-11-24)

Three further practitioner findings that bear on presentation (not on markup):

| Finding | Verbatim | Source |
| --- | --- | --- |
| missing information loses orders | "20% of the overall task failures in the study … could be attributed to incomplete or unclear product information" | NN/g, 2014-08-24 |
| users skim the top of a description | "Users typically skim text when reading online, reading more at the beginning of a description than at the end, and more at the start of a line than the end of a line." | NN/g, 2014-08-24 |
| comparison needs symmetry | "Shoppers considering options for an item, such as size, color, or flavor, expected the same information to be available for all variations." | NN/g, 2019-11-24 |

[source: https://www.nngroup.com/articles/product-descriptions/ — fetched 2026-12-03]
[source: https://www.nngroup.com/articles/ecommerce-product-pages/ — fetched 2026-12-03]

Baymard's contribution is a benchmark claim about the same page type: "only 49% of e-commerce sites have an
overall 'decent' or 'good' UX performance for their product pages, while 51% of sites have 'mediocre' or
worse product page implementations", measured across "344 e-commerce sites" against "110+ PDP guidelines".
That is Baymard's score of Baymard's corpus — `practitioner`, and vendor-published.
[source: https://baymard.com/research/product-page — fetched 2026-12-03]

## 6. What accessibility adds, element by element (`sourced` text, `our decision` mapping)

Precedence: WCAG as a **content** obligation — text alternatives, contrast as content quality — is applied in
[`../quality-management/content-quality.md`](../quality-management/content-quality.md). This table applies the same
normative text to **surface elements**, which is what a PDP implementation owes and what no other area covers.

| Element on a PDP | WCAG 2.2 success criterion | Normative text |
| --- | --- | --- |
| product photo, swatch, icon | 1.1.1 (A) | "All non-text content that is presented to the user has a text alternative that serves the equivalent purpose…" |
| description, spec table, rating breakdown | 1.3.1 (A) | "Information, structure, and relationships conveyed through presentation can be programmatically determined or are available in text." |
| price, availability label, delivery estimate | 1.4.3 (AA) | "contrast ratio of at least 4.5:1…"; large text "at least 3:1" |
| selected-variant chip, focus ring, icon-only control | 1.4.11 (AA) | "at least 3:1 against adjacent color(s)" for "Visual information required to identify user interface components and states" |
| tooltip on a size guide or delivery info | 1.4.13 (AA) | "Where receiving and then removing pointer hover or keyboard focus triggers additional content to become visible and then hidden, the following are true: Dismissible …" |
| every control (facet, quantity, add to basket) | 2.1.1 (A) | "All functionality of the content is operable through a keyboard interface without requiring specific timings for individual keystrokes…" |
| focus indicator | 2.4.7 (AA) | "Any keyboard operable user interface has a mode of operation where the keyboard focus indicator is visible." |
| `next variant` / `see all reviews` links | 2.4.4 (A) | "The purpose of each link can be determined from the link text alone or from the link text together with its programmatically determined link context…" |
| quantity stepper, swatch, close button | 2.5.8 (AA) | "The size of the target for pointer inputs is at least 24 by 24 CSS pixels, except when: Spacing … Equivalent … Inline … User Agent Control … Essential" |
| size/colour selectors | 3.3.2 (A) | "Labels or instructions are provided when content requires user input." |
| selectors and add-to-basket control | 4.1.2 (A) | "the name and role can be programmatically determined; states, properties, and values that can be set by the user can be programmatically set; and notification of changes to these items is available to user agents…" |
| `added to basket` confirmation, stock warning | 4.1.3 (AA) | "status messages can be programmatically determined through role or properties such that they can be presented to the user by assistive technologies without receiving focus." |

[source: https://www.w3.org/TR/WCAG22/ — fetched 2026-12-03]

The mapping cell is `our decision`: WCAG binds content and behaviour, and never names a "product page". Any
statement of the form 'PDP element X violates SC Y' is an interpretation made by whoever writes the audit.

## 7. Where the four publishers disagree

| Question | schema.org | Google Search | Merchant Center | Our decision required |
| --- | --- | --- | --- | --- |
| Is a rating required? | optional property | recommended, with its own review guidelines | not a feed attribute | whether to show ratings at all |
| May the offer be an aggregate? | `AggregateOffer` is valid | only in product snippets; merchant listings need `Offer` | one row per item | single-offer PDP vs range PDP |
| Variant model | `ProductGroup` + `hasVariant` | variant markup is a separate feature with its own doc | `item_group_id` grouping | one URL per variant or one URL with selector (Google: "each product variant has a distinct URL" is what it supports) |
| Price source of truth | any `Number` | page markup, or feed if markup absent: "product snippets may use pricing data from your merchant feed if it's not present in the structured data on the page" | must match the landing page | which system wins on a conflict — no precedence rule was published |

## Sources

- `[source: https://schema.org/Product — fetched 2026-12-03]`
- `[source: https://schema.org/Offer — fetched 2026-12-03]`
- `[source: https://schema.org/AggregateOffer — fetched 2026-12-03]`
- `[source: https://developers.google.com/search/docs/appearance/structured-data/product — fetched 2026-12-03]`
- `[source: https://developers.google.com/search/docs/appearance/structured-data/merchant-listing — fetched 2026-12-03]`
- `[source: https://developers.google.com/search/docs/appearance/structured-data/product-variants — fetched 2026-12-03]`
- `[source: https://support.google.com/merchants/answer/7052112 — fetched 2026-12-03]`
- `[source: https://www.w3.org/TR/WCAG22/ — fetched 2026-12-03]`
- `[source: https://www.nngroup.com/articles/ecommerce-product-pages/ — fetched 2026-12-03]`
- `[source: https://www.nngroup.com/articles/product-descriptions/ — fetched 2026-12-03]`
- `[source: https://baymard.com/research/product-page — fetched 2026-12-03]`

## Undecided / not in sources

- No publisher states which PDP element is *most* important; the ordering in every table above is ours.
- `OfferShippingDetails` and `MerchantReturnPolicy` were fetched and listed as vocabulary, but their property
  tables were not read line by line; this area therefore names them without quoting their sub-properties.
- Nothing fetched defines how a PDP should present a price range when variants differ in price; the
  `AggregateOffer` route is valid schema.org and explicitly not accepted for merchant listings.
- Baymard's 110+ PDP guideline texts are behind a paywall; only the public overview statistics were quoted.
- Whether a PDP must expose a `review` node (as opposed to an `aggregateRating`) for Google is decided by
  the separate review-snippet guidelines, which were not fetched for this area.
