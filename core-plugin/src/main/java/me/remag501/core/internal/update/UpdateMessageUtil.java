package me.remag501.core.internal.update;

import me.remag501.core.internal.update.UpdateChecker.PluginStatus;
import me.remag501.core.internal.update.UpdateChecker.Report;
import me.remag501.core.internal.update.StagingArea.Staged;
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
import java.util.Map;

/** Every text the updater shows: console lines and in-game components. */
public final class UpdateMessageUtil {

    public static final Component PREFIX = Component.text("[BGS] ", NamedTextColor.GOLD);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);
    private static final int PAGE_SIZE = 8;

    private UpdateMessageUtil() {
    }

    /** Lines for the server log after a check. Empty when there's nothing to say. */
    public static List<String> consoleSummary(Report report, Map<String, Staged> staged) {
        List<String> lines = new ArrayList<>();
        List<PluginStatus> todo = notStaged(report.actionable(), staged);
        if (!todo.isEmpty()) {
            lines.add("Updates available (" + todo.size() + " of " + report.plugins().size() + " plugins):");
            int width = todo.stream().mapToInt(s -> s.plugin().name().length()).max().orElse(10);
            for (PluginStatus s : todo) {
                String to = s.target().map(r -> r.version().toString()).orElse("?");
                lines.add(String.format(Locale.ROOT, "  %-" + width + "s %s -> %s   %s",
                        s.plugin().name(), s.plugin().installedText(), to,
                        s.target().map(ReleaseInfo::pageUrl).orElse("")));
            }
            lines.add("Details: /bgs update  |  install: /bgs update <plugin|all>  |  versions: /bgs versions <plugin>");
        }
        for (Staged s : staged.values()) {
            lines.add("Staged: " + s.plugin() + " " + s.to() + " (applies when the server stops)");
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
    /** Updates that aren't already staged at the version they'd move to. */
    public static List<PluginStatus> notStaged(List<PluginStatus> statuses, Map<String, Staged> staged) {
        return statuses.stream().filter(s -> {
            Staged st = staged.get(s.plugin().name().toLowerCase(Locale.ROOT));
            return st == null || s.target().map(r -> !r.version().toString().equals(st.to())).orElse(true);
        }).toList();
    }

    public static Component joinNotice(List<PluginStatus> todo, boolean canInstall) {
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
        msg = msg.append(Component.text(" "))
                .append(button("[Details]", "/bgs update", "Show the status of every BGS plugin"));
        if (canInstall) {
            msg = msg.append(Component.text(" "))
                    .append(button("[Update all]", "/bgs update all", "Download and stage every update; applies on restart"));
        }
        return msg;
    }

    /** The {@code /bgs update} status table. */
    public static List<Component> statusTable(Report report, Map<String, Staged> staged, boolean checking) {
        List<Component> out = new ArrayList<>();
        out.add(PREFIX.append(Component.text("Plugin status", NamedTextColor.YELLOW))
                .append(Component.text("  (checked " + ago(report.checkedAt()) + ") ", NamedTextColor.GRAY))
                .append(checking ? Component.text("checking…", NamedTextColor.GRAY)
                        : button("[Check now]", "/bgs update check", "Ask GitHub again")));
        for (PluginStatus s : report.plugins()) {
            out.add(statusLine(s, staged.get(s.plugin().name().toLowerCase(Locale.ROOT))));
        }
        // New installs aren't on the server yet, so they have no status line of their own.
        java.util.Set<String> listed = new java.util.HashSet<>();
        report.plugins().forEach(s -> listed.add(s.plugin().name().toLowerCase(Locale.ROOT)));
        for (Staged st : staged.values()) {
            if (!listed.contains(st.plugin().toLowerCase(Locale.ROOT))) {
                out.add(Component.text(" " + st.plugin() + " ", NamedTextColor.WHITE)
                        .append(Component.text("not installed", NamedTextColor.GRAY))
                        .append(Component.text(" ⏳ " + st.to() + " staged (" + st.kind() + ", restart to apply)",
                                NamedTextColor.GOLD))
                        .append(Component.text(" "))
                        .append(button("[Cancel]", "/bgs update cancel " + st.repo(), "Un-stage this install")));
            }
        }
        if (!notStaged(report.actionable(), staged).isEmpty()) {
            out.add(button(" [Update all]", "/bgs update all", "Download and stage every update; applies on restart"));
        }
        if (!staged.isEmpty()) {
            out.add(Component.text(" Staged updates apply when the server stops. ", NamedTextColor.GRAY)
                    .append(button("[Cancel all]", "/bgs update cancel all", "Un-stage every update")));
        }
        return out;
    }

    private static Component statusLine(PluginStatus s, Staged staged) {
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
        if (staged != null) {
            state = Component.text(" ⏳ " + staged.to() + " staged (" + staged.kind() + ", restart to apply)",
                    NamedTextColor.GOLD);
        }
        line = line.append(state);
        if (s.channel() == UpdaterConfig.Channel.RC) {
            line = line.append(Component.text(" [rc]", NamedTextColor.DARK_AQUA));
        }
        if (staged != null) {
            line = line.append(Component.text(" "))
                    .append(button("[Cancel]", "/bgs update cancel " + s.plugin().repo(), "Un-stage this update"));
        } else if (s.actionable() && s.target().isPresent()) {
            line = line.append(Component.text(" "))
                    .append(button("[Update]", "/bgs update " + s.plugin().repo(),
                            "Download and stage " + s.target().get().version() + "; applies on restart"))
                    .append(Component.text(" "))
                    .append(link("[Release]", s.target().get().pageUrl(), "Open the release notes on GitHub"));
        }
        return line.append(Component.text(" "))
                .append(button("[Versions]", "/bgs versions " + s.plugin().repo(), "List every release"));
    }

    /** The {@code /bgs versions <plugin>} list. */
    public static List<Component> versions(PluginStatus s, Staged staged, int page) {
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
            boolean isStaged = staged != null && Version.parse(staged.to()).map(r.version()::equals).orElse(false);
            if (isStaged) {
                line = line.append(Component.text("  ⏳ staged", NamedTextColor.GOLD));
            } else if (!installed) {
                line = line.append(Component.text("  ")).append(button("[Install]",
                        "/bgs update " + s.plugin().repo() + " " + r.version(),
                        "Download and stage " + r.version() + "; applies on restart"));
            }
            out.add(line.append(Component.text("  ")).append(link("[Page]", r.pageUrl(), "Open on GitHub")));
        }
        if (p < pages) {
            out.add(button(" [Next page]", "/bgs versions " + s.plugin().repo() + " " + (p + 1), "Older releases"));
        }
        return out;
    }

    /** Reply after a jar was downloaded, verified and staged. */
    public static Component staged(Staged s) {
        String verb = switch (s.kind()) {
            case "rollback" -> "Rollback to ";
            case "install" -> "Install of ";
            default -> "";
        };
        return PREFIX.append(Component.text("✔ " + verb + s.plugin() + " " + s.to() + " staged", NamedTextColor.GREEN))
                .append(Component.text(s.sha256().isEmpty() ? " (from backup)"
                        : " (sha256 verified)", NamedTextColor.GRAY));
    }

    /** A release that needs a newer BGSCore, with a button to stage BGSCore first. */
    public static Component needsNewerCore(String message) {
        return PREFIX.append(Component.text("✖ " + message + ". ", NamedTextColor.RED))
                .append(button("[Update BGSCore]", "/bgs update core",
                        "Stage the newest BGSCore, then run this again (or use /bgs update all)"));
    }

    public static Component missingDependencies(String plugin, List<String> missing) {
        return warn(plugin + " also needs " + String.join(", ", missing)
                + " to start; install " + (missing.size() == 1 ? "it" : "them") + " before restarting.");
    }

    /** {@code /bgs install} with no plugin: what can be installed. */
    public static Component installable(List<String> repos) {
        if (repos.isEmpty()) {
            return info("Every BGS plugin is already installed.");
        }
        Component msg = PREFIX.append(Component.text("Not installed: ", NamedTextColor.YELLOW));
        for (int i = 0; i < repos.size(); i++) {
            if (i > 0) {
                msg = msg.append(Component.text(" "));
            }
            msg = msg.append(button("[" + repos.get(i) + "]", "/bgs install " + repos.get(i),
                    "Download and stage the newest release; applies on restart"));
        }
        return msg;
    }

    public static Component restartHint(String which) {
        return PREFIX.append(Component.text("Restart the server to apply. ", NamedTextColor.YELLOW))
                .append(button("[Undo]", "/bgs update cancel " + which, "Un-stage before the restart"));
    }

    public static Component warn(String text) {
        return PREFIX.append(Component.text("⚠ " + text, NamedTextColor.GOLD));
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
