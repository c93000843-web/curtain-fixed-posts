package local.fixedposts;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;

@Mod("curtain_fixed_auto")
public final class FixedPosts {
    private record Post(String name, String command) {}
    private static final Post[] POSTS = {};
    private static final System.Logger LOG = System.getLogger("curtain_fixed_auto");
    private MinecraftServer active;
    private List<Post> queue = List.of();
    private int next;
    private int delay;

    public FixedPosts() {
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener(this::registerCommands);
        bus.addListener(this::started);
        bus.addListener(this::tick);
        bus.addListener(this::stopping);
    }

    private void started(ServerStartedEvent event) {
        var server = event.getServer();
        var path = postFile(server);
        if (path == null) return;
        try {
            queue = new ArrayList<>(readPosts(path).values());
        } catch (IOException | IllegalArgumentException failure) {
            LOG.log(System.Logger.Level.WARNING, "Could not read fixed posts.", failure);
            return;
        }
        if (queue.isEmpty()) return;
        active = server;
        next = 0;
        delay = 40;
        LOG.log(System.Logger.Level.INFO, "Fixed posts armed for the current world.");
    }

    private void tick(TickEvent.ServerTickEvent event) {
        var server = event.getServer();
        if (event.phase != TickEvent.Phase.END || server != active) return;
        var players = server.m_6846_(); // getPlayerList
        if (players.m_11314_().isEmpty() || --delay > 0) return;
        var commands = server.m_129892_(); // getCommands
        if (commands.m_82094_().getRoot().getChild("player") == null) {
            LOG.log(System.Logger.Level.WARNING, "Curtain /player is unavailable; fixed posts skipped.");
            active = null;
            return;
        }
        var post = queue.get(next++);
        if (players.m_11255_(post.name()) == null) { // getPlayerByName
            try {
                int result = commands.m_230957_(server.m_129893_(), post.command());
                LOG.log(result > 0 ? System.Logger.Level.INFO : System.Logger.Level.WARNING,
                        "Restore request for {0} returned {1}.", post.name(), result);
            } catch (RuntimeException failure) {
                LOG.log(System.Logger.Level.WARNING, "Could not restore " + post.name(), failure);
            }
        }
        delay = 20;
        if (next == queue.size()) {
            LOG.log(System.Logger.Level.INFO, "All fixed posts checked.");
            active = null;
        }
    }

    private static Path postFile(MinecraftServer server) {
        // Forge runtime name f_78180_ is LevelResource.DATAPACK_DIR.
        Path packs = server.m_129843_(LevelResource.f_78180_).toAbsolutePath().normalize();
        return packs.getParent().resolve("curtain-fixed-posts.properties");
    }

    private static LinkedHashMap<String, Post> readPosts(Path path) throws IOException {
        var result = new LinkedHashMap<String, Post>();
        for (Post post : POSTS) result.put(post.name().toLowerCase(Locale.ROOT), post);
        if (!Files.exists(path)) return result;
        var props = new Properties();
        try (var in = Files.newInputStream(path)) { props.load(in); }
        if ("1".equals(props.getProperty(".snapshot"))) result.clear();
        for (String name : props.stringPropertyNames().stream().sorted().toList()) {
            if (name.equals(".snapshot")) continue;
            String command = props.getProperty(name);
            if (!name.matches("[A-Za-z0-9_]{1,16}")
                    || !command.matches("player " + name + " spawn at [-0-9.Ee+]+ [-0-9.Ee+]+ [-0-9.Ee+]+ facing [-0-9.Ee+]+ [-0-9.Ee+]+ in minecraft:(overworld|the_nether|the_end) in survival")) {
                throw new IOException("Invalid fixed post: " + name);
            }
            result.put(name.toLowerCase(Locale.ROOT), new Post(name, command));
        }
        return result;
    }

    private void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.m_82127_("botpost")
                .requires(source -> source.m_6761_(2))
                .then(Commands.m_82127_("list").executes(context -> listPosts(context.getSource())))
                .then(Commands.m_82127_("remove")
                        .then(Commands.m_82129_("name", StringArgumentType.word())
                                .executes(context -> removePost(context.getSource(),
                                        StringArgumentType.getString(context, "name")))))
                .then(Commands.m_82127_("save")
                        .then(Commands.m_82129_("name", StringArgumentType.word())
                                .executes(context -> savePost(context.getSource(),
                                        StringArgumentType.getString(context, "name"))))));
    }

    private int listPosts(CommandSourceStack source) {
        Path path = postFile(source.m_81377_());
        if (path == null) return fail(source, "Bot posts are unavailable in this world.");
        try {
            var posts = readPosts(path);
            source.m_288197_(() -> Component.m_237113_("Saved bot posts: " + posts.size()), false);
            for (Post post : posts.values()) {
                String[] args = post.command().split(" ");
                String summary = String.format(Locale.ROOT, "%s | %s | %.2f, %.2f, %.2f | %.1f / %.1f",
                        post.name(), args[11], Double.parseDouble(args[4]), Double.parseDouble(args[5]),
                        Double.parseDouble(args[6]), Double.parseDouble(args[8]), Double.parseDouble(args[9]));
                source.m_288197_(() -> Component.m_237113_(summary), false);
            }
            return posts.size();
        } catch (IOException | IllegalArgumentException failure) {
            LOG.log(System.Logger.Level.WARNING, "Could not list fixed posts.", failure);
            return fail(source, "Could not read posts. See the game log.");
        }
    }

    private int removePost(CommandSourceStack source, String name) {
        MinecraftServer server = source.m_81377_();
        Path path = postFile(server);
        if (path == null) return fail(source, "Bot posts are unavailable in this world.");
        try {
            var posts = readPosts(path);
            Post removed = posts.remove(name.toLowerCase(Locale.ROOT));
            if (removed == null) return fail(source, "No saved post named " + name + ".");
            writePosts(path, posts);
            if (active == server && next < queue.size()) {
                queue.subList(next, queue.size()).removeIf(post -> post.name().equalsIgnoreCase(name));
                if (next == queue.size()) active = null;
            }
            source.m_288197_(() -> Component.m_237113_("Removed post: " + removed.name()
                    + ". Online bot was left in place."), false);
            return 1;
        } catch (IOException | IllegalArgumentException failure) {
            LOG.log(System.Logger.Level.WARNING, "Could not remove fixed post " + name, failure);
            return fail(source, "Could not remove the post. See the game log.");
        }
    }

    private int savePost(CommandSourceStack source, String requested) {
        MinecraftServer server = source.m_81377_();
        Path path = postFile(server);
        if (path == null) return fail(source, "Bot posts are unavailable in this world.");
        var player = server.m_6846_().m_11255_(requested);
        if (player == null || !(player instanceof dev.dubhe.curtain.features.player.patches.EntityPlayerMPFake)) {
            return fail(source, "No online Curtain fake player named " + requested + ".");
        }
        String name = player.m_36316_().getName();
        if (!name.matches("[A-Za-z0-9_]{1,16}")) return fail(source, "Unsupported fake player name.");
        String dimension = player.m_9236_().m_46472_().m_135782_().toString();
        if (!List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end").contains(dimension)) {
            return fail(source, "Unsupported dimension: " + dimension);
        }
        String command = String.format(Locale.ROOT, "player %s spawn at %.15f %.15f %.15f facing %.9f %.9f in %s in survival",
                name, player.m_20185_(), player.m_20186_(), player.m_20189_(),
                player.m_146908_(), player.m_146909_(), dimension);
        try {
            var posts = readPosts(path);
            boolean replaced = posts.put(name.toLowerCase(Locale.ROOT), new Post(name, command)) != null;
            writePosts(path, posts);
            if (!readPosts(path).get(name.toLowerCase(Locale.ROOT)).command().equals(command)) {
                throw new IOException("Post readback mismatch");
            }
            source.m_288197_(() -> Component.m_237113_((replaced ? "Updated " : "Saved ")
                    + name + " in " + dimension + "."), false);
            return 1;
        } catch (IOException | IllegalArgumentException failure) {
            LOG.log(System.Logger.Level.WARNING, "Could not save fixed post " + name, failure);
            return fail(source, "Could not save the post. See the game log.");
        }
    }

    private static void writePosts(Path path, LinkedHashMap<String, Post> posts) throws IOException {
        var props = new Properties();
        // The marker makes the file authoritative, including after deleting a seeded post.
        props.setProperty(".snapshot", "1");
        for (Post post : posts.values()) props.setProperty(post.name(), post.command());
        Path temp = path.resolveSibling(path.getFileName() + ".pending");
        try (var out = Files.newOutputStream(temp)) { props.store(out, "Curtain fixed posts"); }
        try {
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static int fail(CommandSourceStack source, String message) {
        source.m_81352_(Component.m_237113_(message));
        return 0;
    }
    private void stopping(ServerStoppingEvent event) {
        if (event.getServer() == active) active = null;
    }
}