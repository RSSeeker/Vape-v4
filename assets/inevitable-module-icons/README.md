# Module icon source textures

These PNGs are the original 16×16 item and block textures from the user-supplied
[Drive folder](https://drive.google.com/drive/folders/13kYpKFR2raBEDZZLgy2Jr3o8UWWhfKNo).
`sources.tsv` records their original subfolders, Drive file IDs and sprite order.
They are source artwork; the client bundles the generated sheet instead of loading
from Drive or depending on Minecraft's resource pack.

To regenerate the sheet with a JDK from the repository root:

```sh
mkdir -p build/icon-tool
javac --release 8 -d build/icon-tool tools/BuildInevitableModuleIcons.java
java -cp build/icon-tool BuildInevitableModuleIcons assets/inevitable-module-icons \
  src/main/resources/resources/textures/inevitable-module-icons.png
```

The builder copies source pixels without resampling and adds two pixels of edge
padding to each tile. Keep the ordered list in `InevitableModuleIcons` synchronized
with the manifest when changing tiles. The icon tests check the source pixels,
sprite order, mappings, layout and renderer paths; the resource parity pin must
also be updated for a reviewed sheet change.
