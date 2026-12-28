# The pictures of the README and of the guide

A program makes all of them, so they can be made again when the app looks different:

    mvnw.cmd test -Dtest=MakePictures

It takes about two minutes and writes `docs/images` anew: the pictures of the pages and of the windows, `themes.png` and `isolated-tech.gif`. Run it on Windows, because Windows Classic exists only there. No window appears on your screen.

**Nothing in the pictures is real.** The characters, their corporation, their ISK and the chat are made up, and so are the portraits. The program doesn't read your characters, your EVE folders or your settings: the app runs with a home of its own in `target/pictures`, and a stand-in answers instead of EVE. Only what everyone can see comes from the internet, such as the names and the icons of the items, the map and the prices. The program keeps it for 30 days.

Look at the pictures before you commit them, and read what the program says. A line that starts with `PROBLEM:` names a button that is gone, a text that doesn't fit, or a page that never comes to rest.

## Where to change what

Everything is in `src/test/java/com/evefarm`.

| To change | See |
| --- | --- |
| which page is shown, how large, and what is clicked first | `pictures/Scene.java` |
| which windows are shown | `pictures/Sitting.java` and `ui/AppWindow.java` |
| the characters and everything they own | `pictures/account` |
| the order, the titles and the texts of the GIF | `pictures/MakePictures.java` |

A new picture also needs its place in the README or in the guide: `PicturesTest` checks that each one is shown there.
