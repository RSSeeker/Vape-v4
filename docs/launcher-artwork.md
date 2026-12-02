# Launcher artwork

The 16:9 start page embeds a dark lunar background generated for this project
and a rasterized **Inevitable** wordmark. The wordmark lettering was created
using [Cormorant Garamond](https://github.com/google/fonts/tree/main/ofl/cormorantgaramond)
by Christian Thalmann and the Cormorant Project Authors. The typeface is licensed
under the [SIL Open Font License 1.1](https://github.com/google/fonts/blob/main/ofl/cormorantgaramond/OFL.txt);
the Cormorant font file itself is not shipped in the launcher.

The background is embedded at 1920×1080 and the wordmark at three times its
logical display size. The user interface is drawn separately and scales with
DPI; the offscreen Windows render test also exports a 1920×1080 preview.
The ordinary launcher window prefers 1280×720 logical pixels at 100% DPI and
shrinks to fit the primary display's available work area when necessary.
