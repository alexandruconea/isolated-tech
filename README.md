# Isolated Tech

A desktop app for Windows and Linux that keeps all your EVE Online characters in one place: what they own, what they earn and what to do next.

![The pages of Isolated Tech, one after another: net worth, market, loyalty points, Abyss runs, map, industry, planets, mining and skills](docs/images/isolated-tech.gif)

<sub>The characters and the numbers in the pictures are made up.</sub>

**[Download](https://github.com/legatemalpais/isolated-tech/releases/latest)** · **[Guide, with pictures of every page](guide.md)**

## What it does

- **Values:** what your characters and corporations own, how it changed and where it is heading.
- **Wallet:** journal, transactions, market orders and contracts, kept even after EVE stops showing them.
- **Market:** the market of the game, with every order, the price history and the trade hubs side by side.
- **LP Store:** what your loyalty points are worth in every offer, and what your missions bring in.
- **NPC Kills:** your kills, officers and their drops, read from your game logs.
- **Abyss:** a timer that starts and stops by itself, with the loot and the ISK per hour of every run.
- **Map:** routes, jump drive plans, kills, sovereignty, your assets, the hostiles your intel channels report, and an overlay above the game.
- **Industry:** what is worth building and what it costs, with invention, components and reactions.
- **Planets:** when your colonies need you, what your characters could make in any constellation, a template to build every product with, and an editor to draw your own.
- **Mining:** what every ore, ice and gas is worth raw, compressed or refined, and everything you mined.
- **Standings and Skills:** standings, agents, skill plans, implants and jump clones.
- **Alerts:** a notification or a voice when a player attacks you, you are decloaked or a hostile is close.
- **Themes:** light, dark, and one with the look and the icons of the game, all of them at up to twice the usual size.

## Download

**Windows:** download `IsolatedTech-<version>-win64.zip` from the [latest release](https://github.com/legatemalpais/isolated-tech/releases/latest), unzip it anywhere and run `IsolatedTech.exe`.

**Linux** (64-bit): download `IsolatedTech-<version>-linux-x64.tar.gz` from the [latest release](https://github.com/legatemalpais/isolated-tech/releases/latest), extract it anywhere and run `IsolatedTech/bin/IsolatedTech`. It needs `libsecret` and a keyring, which most desktops already have. On Ubuntu, Debian or Mint, `sudo apt install libsecret-1-0 gnome-keyring` adds them.

Java is included, so there is nothing else to install. Open **File > Characters... > Add Character...** and log in with your EVE account in the browser window that opens. After that, Isolated Tech tells you when there is a new version and installs it when you say so.

## Coming from EVE Farm

Isolated Tech was called EVE Farm until version 1.0.51. EVE Farm can't install it by itself, so make a backup in EVE Farm with **Options > Backup Data...**, close it, then download Isolated Tech and run it. Your characters, logins and history are already there, and EVE Farm can't open them anymore afterwards.

**Don't delete the `.evefarm` folder in your user folder: that is your data.** The guide has [all the steps](guide.md#coming-from-eve-farm).

## Your data

Everything stays on your computer. You log in on EVE's own page, so Isolated Tech never sees your password, and it keeps your logins encrypted. It has no telemetry and sends nothing to its developer. The guide says [what it connects to](guide.md#your-data-and-privacy), how it makes [backups](guide.md#backups-and-restoring) and how to [uninstall it](guide.md#uninstalling).

## Building from source

You need JDK 25, on 64-bit (x64) Windows or Linux. The app you build only runs on these two.

- `mvnw.cmd verify` (Windows) or `./mvnw verify` (Linux) builds the app and runs the tests.
- `packaging\build-exe.cmd` creates `IsolatedTech.exe` and the release zip in `packaging\dist`.
- `sh packaging/linux/package.sh <version>`, on Linux after `./mvnw verify`, creates the Linux app and its `.tar.gz` in `dist`.
- `mvnw.cmd test -Dtest=MakePictures` makes the pictures of this page and of the guide again. [How it works](docs/README.md).

## License

Isolated Tech's own code is released under the [MIT License](LICENSE). The license doesn't cover EVE Online's names, images or game data, which belong to their owners (see Trademarks below).

The icons are from Font Awesome Free by Fonticons, Inc., under the Creative Commons Attribution 4.0 License. See [fontawesome.com/license/free](https://fontawesome.com/license/free) ([copy](src/main/resources/icons/fontawesome/LICENSE.txt)).

The New Eden theme uses icons of the EVE Online client, which belong to CCP hf., and a changed copy of the font Saira Semi Condensed by the Saira Project Authors, under the SIL Open Font License 1.1. See the [notice about the icons](src/main/resources/icons/eve/NOTICE.txt) and the [license of the font](src/main/resources/fonts/OFL.txt).

The Denk theme uses the font IBM Plex Sans by IBM Corp., under the SIL Open Font License 1.1. See the [license of the font](src/main/resources/fonts/IBMPlexSans-OFL.txt).

## Trademarks

© 2014 CCP hf. All rights reserved. "EVE", "EVE Online", "CCP", and all related logos and images are trademarks or registered trademarks of CCP hf.

Isolated Tech is an independent, fan-made application that uses the official EVE Online APIs under the EVE Developer License Agreement. It is not made, endorsed or supported by Fenris Creations (formerly CCP Games), is not affiliated with it in any way, and Fenris Creations is not responsible for its content or functioning.
