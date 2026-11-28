# Curtain Fixed Posts

A Forge 1.20.1 add-on for Curtain 1.3.2. Save an online Curtain fake player's fixed position, facing and dimension, then restore its post on the next world start after a player joins. Supports the Overworld, Nether and End.

Install the JAR alongside Curtain on the host. For singleplayer, use the local mods folder. Start with an empty list. As an operator:

- /botpost save NAME — register an online Curtain fake player or update its post.
- /botpost list — show saved posts, dimensions, positions and rotations.
- /botpost remove NAME — remove a post from automatic restoration; an online bot stays in place.

Posts are stored per world in curtain-fixed-posts.properties. Restoration skips already online names. It does not restore attack or use actions. The personal build was verified in singleplayer. This generalized build is a preview and has been compiled but not independently play-tested.

## Build

Use JDK 17 or later. Compile src/main/java/local/fixedposts/FixedPosts.java with javac --release 17 -proc:none, using the Minecraft 1.20.1 SRG client JAR, Forge 47.4.20 universal and javafmllanguage, Forge EventBus 6.2.33, Brigadier 1.1.8, Authlib 4.0.43, and Curtain 1.3.2 on the classpath. Add src/main/resources to the compiled class output and package that directory using jar cf. The game libraries come from your existing Forge installation and are not distributed with this project.

## Attribution

Independent add-on for [Curtain](https://github.com/Gu-ZT/Curtain). [Curtain Fixer](https://github.com/Lin1848624/curtain-fixer) was reviewed as a reference for the problem. This implementation was written with Codex. Released under the MIT License.
