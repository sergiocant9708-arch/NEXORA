# NEXORA 0.9.5 — Offline wallpaper library

## Product requirements

- Six bundled categories: Anime y fantasía, Casas y mansiones, Ciudades futuristas,
  Naturaleza, Autos deportivos, Espacio y galaxias.
- Each published category must contain at least 9 and at most 18 videos.
- Videos must be stored inside the application package and work with airplane mode enabled.
- Bundled wallpapers are separate from the user's imported media library.
- The catalog must show title, preview/thumbnail, category and attribution/license details.
- The app must not claim a category is populated until the required video assets are actually packaged.

## Asset layout

Place each MP4 under:

`app/src/main/assets/offline-wallpapers/videos/<category>/<filename>.mp4`

Register it in `app/src/main/assets/offline-wallpapers/catalog.json`:

```json
{
  "id": "unique-id",
  "title": "Visible wallpaper title",
  "asset": "offline-wallpapers/videos/category/file.mp4",
  "license": "Exact license name and version",
  "source": "Original source page URL",
  "attribution": "Creator credit, if required"
}
```

## Rights clearance — mandatory

A free download is not automatically safe to redistribute inside an APK. Before adding an asset, archive its source URL, creator, exact license text/version, download date, and any attribution requirements. Exclude clips with unclear rights, third-party characters/franchises, identifiable people without suitable releases, trademarks/logos that imply endorsement, or license terms that prohibit redistribution in software.

NASA Science Visualization Studio states that its visualizations are public domain unless otherwise noted; individual items can include third-party licensed music. Only use eligible clips and remove audio tracks when the page identifies licensed music. NASA imagery must not imply NASA endorsement and must follow its media guidelines.

Mixkit has both Free and Restricted stock-video licenses. Do not assume every Mixkit clip has the Free license. Its terms also restrict making items available to third parties or commercially exploiting the items as standalone assets. Obtain written clarification from Mixkit/Envato before bundling its stock clips as selectable wallpaper files inside a distributable app.

## Current implementation status

The manifest and runtime validation are in place. The six categories are registered with the required 9–18 limits. The video lists are intentionally empty until individual assets pass redistribution review and are physically added to the APK. This prevents shipping an empty catalog disguised as a completed video library or distributing assets without sufficient rights.
