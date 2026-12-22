package me.remag501.core.internal.update;

import me.remag501.core.internal.update.UpdateChecker.PluginStatus;
import me.remag501.core.internal.update.UpdateChecker.Report;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Every text the updater shows: console lines and in-game components. */
public final class UpdateMessageUtil {

    public static final Component PREFIX = Component.text("[BGS] ", NamedTextColor.GOLD);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);
    private static final int PAGE_SIZE = 8;

    private UpdateMessageUtil() {
    }

    /** Lines for the server log after a check. Empty when there's nothing to say. */
    public static List<String> consoleSummary(Report report) {
        List<String> lines = new ArrayList<>();
        List<PluginStatus> todo = report.actionable();
        if (!todo.isEmpty()) {
            lines.add("Updates available (" + todo.size() + " of " + report.plugins().size() + " plugins):");
            int width = todo.stream().mapToInt(s -> s.plugin().name().length()).max().orElse(10);
            for (PluginStatus s : todo) {
                String to = s.target().map(r -> r.version().toString()).orElse("?");
                lines.add(String.format(Locale.ROOT, "  %-" + width + "s %s -> %s   %s",
                        s.plugin().name(), s.plugin().installedText(), to,
                        s.target().map(ReleaseInfo::pageUrl).orElse("")));
            }
            lines.add("Details: /bgs update  |  versions: /bgs versions <plugin>");
        }
        for (PluginStatus s : report.plugins()) {
            if (s.state() == UpdateChecker.State.ERROR) {
                lines.add("Couldn't check " + s.plugin().name() + ": " + s.error());
            } else if (s.state() == UpdateChecker.State.PINNED && !s.error().isEmpty()) {
                lines.add(s.plugin().name() + ": " + s.error());
            }
        }
        return lines;
    }

    /** Short message for an admin who just joined. */
    public static Component joinNotice(Report report) {
        List<PluginStatus> todo = report.actionable();
        Component msg = PREFIX.append(Component.text(
                todo.size() == 1 ? "1 plugin update available: " : todo.size() + " plugin updates available: ",
                NamedTextColor.YELLOW));
        for (int i = 0; i < todo.size(); i++) {
            PluginStatus s = todo.get(i);
            if (i > 0) {
                msg = msg.append(Component.text(", ", NamedTextColor.GRAY));
            }
            msg = msg.append(Component.text(s.plugin().name() + " "
                    + s.target().map(r -> r.version().toString()).orElse("?"), NamedTextColor.WHITE));
        }
        return msg.append(Component.text(" "))
                .append(button("[Details]", "/bgs update", "Show the status of every BGS plugin"));
    }

    /** The {@code /bgs update} status table. */
    public static List<Component> statusTable(Report report, boolean checking) {
        List<Component> out = new ArrayList<>();
        out.add(PREFIX.append(Component.text("Plugin status", NamedTextColor.YELLOW))
                .append(Component.text("  (checked " + ago(report.checkedAt()) + ") ", NamedTextColor.GRAY))
                .append(checking ? Component.text("checking…", NamedTextColor.GRAY)
                        : button("[Check now]", "/bgs update check", "Ask GitHub again")));
        for (PluginStatus s : report.plugins()) {
            out.add(statusLine(s));
        }
        return out;
    }

    private static Component statusLine(PluginStatus s) {
        String latest = s.target().map(r -> r.version().toString()).orElse("–");
        Component line = Component.text(" " + s.plugin().name() + " ", NamedTextColor.WHITE)
                .append(Component.text(s.plugin().installedText(), NamedTextColor.GRAY));
        Component state = switch (s.state()) {
            case UP_TO_DATE -> Component.text(" ✔ up to date", NamedTextColor.GREEN);
            case UPDATE_AVAILABLE -> Component.text(" ⬆ " + latest + " available", NamedTextColor.YELLOW);
            case AHEAD -> Component.text(" ★ newer than latest release (" + latest + ")", NamedTextColor.AQUA);
            case PINNED -> s.pinMatches()
                    ? Component.text(" 📌 pinned to " + s.pin(), NamedTextColor.LIGHT_PURPLE)
                    : Component.text(" 📌 pinned to " + s.pin() + ", not installed"
                            + (s.target().isEmpty() ? " (not on GitHub)" : ""), NamedTextColor.LIGHT_PURPLE);
            case NO_RELEASES -> Component.text(" – no releases yet", NamedTextColor.GRAY);
            case UNKNOWN_VERSION -> Component.text(" ? unrecognised version (latest " + latest + ")",
                    NamedTextColor.GRAY);
            case ERROR -> Component.text(" ⚠ couldn't check: " + s.error(), NamedTextColor.RED);
        };
        line = line.append(state);
        if (s.channel() == UpdaterConfig.Channel.RC) {
            line = line.append(Component.text(" [rc]", NamedTextColor.DARK_AQUA));
        }
        if (s.actionable() && s.target().isPresent()) {
            line = line.append(Component.text(" "))
                    .append(link("[Release]", s.target().get().pageUrl(), "Open the release on GitHub"));
        }
        return line.append(Component.text(" "))
                .append(button("[Versions]", "/bgs versions " + s.plugin().shortName(), "List every release"));
    }

    /** The {@code /bgs versions <plugin>} list. */
    public static List<Component> versions(PluginStatus s, int page) {
        List<Component> out = new ArrayList<>();
        List<ReleaseInfo> all = s.releases();
        int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int p = Math.min(Math.max(1, page), pages);
        out.add(PREFIX.append(Component.text(s.plugin().name() + " releases", NamedTextColor.YELLOW))
                .append(Component.text("  page " + p + "/" + pages + " · installed "
                        + s.plugin().installedText(), NamedTextColor.GRAY)));
        if (all.isEmpty()) {
            out.add(Component.text(" No releases yet.", NamedTextColor.GRAY));
            return out;
        }
        for (ReleaseInfo r : all.subList((p - 1) * PAGE_SIZE, Math.min(all.size(), p * PAGE_SIZE))) {
            boolean installed = s.plugin().installed().map(v -> v.equals(r.version())).orElse(false);
            boolean pinned = s.pin() != null && Version.parse(s.pin()).map(v -> v.equals(r.version())).orElse(false);
            Component line = Component.text(" " + r.version(), installed ? NamedTextColor.GREEN : NamedTextColor.WHITE)
                    .append(Component.text("  " + DATE.format(r.published()), NamedTextColor.GRAY));
            if (r.version().isReleaseCandidate()) {
                line = line.append(Component.text("  rc", NamedTextColor.DARK_AQUA));
            }
            if (installed) {
                line = line.append(Component.text("  ← installed", NamedTextColor.GREEN));
            }
            if (pinned) {
                line = line.append(Component.text("  📌 pinned", NamedTextColor.LIGHT_PURPLE));
            }
            out.add(line.append(Component.text("  ")).append(link("[Page]", r.pageUrl(), "Open on GitHub")));
        }
        if (p < pages) {
            out.add(button(" [Next page]", "/bgs versions " + s.plugin().shortName() + " " + (p + 1), "Older releases"));
        }
        return out;
    }

    /** Phase 1 answer to {@code /bgs update <plugin> [version]}: where to get the jar. */
    public static Component manualDownload(BgsPluginRegistry.BgsPlugin plugin, ReleaseInfo r) {
        ReleaseInfo.Asset jar = r.jar().orElseThrow();
        return PREFIX.append(Component.text("In-game installs come in the next BGSCore update. Get ", NamedTextColor.YELLOW))
                .append(link(jar.name(), jar.downloadUrl(), "Download " + jar.name()))
                .append(Component.text(", replace the old " + plugin.name()
                        + " jar in plugins/ and restart. ", NamedTextColor.YELLOW))
                .append(link("[Release notes]", r.pageUrl(), "Open the release on GitHub"));
    }

    public static Component info(String text) {
        return PREFIX.append(Component.text(text, NamedTextColor.YELLOW));
    }

    public static Component error(String text) {
        return PREFIX.append(Component.text(text, NamedTextColor.RED));
    }

    private static Component button(String label, String command, String hover) {
        return Component.text(label, NamedTextColor.AQUA)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(Component.text(hover)));
    }

    private static Component link(String label, String url, String hover) {
        return Component.text(label, NamedTextColor.AQUA, TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl(url))
                .hoverEvent(HoverEvent.showText(Component.text(hover)));
    }

    private static String ago(Instant when) {
        long minutes = Duration.between(when, Instant.now()).toMinutes();
        if (minutes < 1) {
            return "just now";
        }
        return minutes < 120 ? minutes + " min ago" : (minutes / 60) + " h ago";
    }
}
