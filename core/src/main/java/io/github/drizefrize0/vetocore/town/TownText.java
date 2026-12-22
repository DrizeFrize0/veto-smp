package io.github.drizefrize0.vetocore.town;

import static io.github.drizefrize0.vetocore.town.TownService.GOLD;
import static io.github.drizefrize0.vetocore.town.TownService.ICE;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

/** The chat line players see for each {@link Happening}. Null = nothing in chat. */
final class TownText {

    static final Component PREFIX = Component.text("[Town] ", GOLD, TextDecoration.BOLD);

    private TownText() {
    }

    static Component broadcast(Happening h) {
        Map<String, Object> d = h.data();
        String name = String.valueOf(d.get("name"));
        return switch (h.type()) {
            case RULE_ANNOUNCED -> Component.text()
                    .append(Component.text("📜 New rule: ", ICE).decoration(TextDecoration.BOLD, false))
                    .append(Component.text(name, kindColour(d)).decoration(TextDecoration.BOLD, true))
                    .append(Component.text(" (" + d.get("kind") + ") " + d.get("description"), NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                    .append(Component.text(" It starts in " + TownCalendar.left(Instant.ofEpochMilli(((Number) d.get("liveAt")).longValue()), Instant.now())
                            + " unless the mayor vetoes it. ", ICE).decoration(TextDecoration.BOLD, false))
                    .append(TownService.button("[/veto]", "/veto"))
                    .build();
            case RULE_LIVE -> plain("⚖ " + name + " is now in force until the end of the month.", ICE);
            case RULE_VETOED -> plain("✋ Mayor " + d.get("mayor") + " vetoed " + name + "! " + d.get("vetoesLeft") + " veto"
                    + (((Number) d.get("vetoesLeft")).intValue() == 1 ? "" : "es") + " left this month.", GOLD);
            case RULES_EXPIRED -> plain("🗓 New month: last month's rules are over. A new rule drops at noon.", ICE);
            case NOMINATIONS_OPEN -> Component.text()
                    .append(plain("🗳 Mayor nominations are open! Run with /mayor run <slogan> and get " + d.get("signaturesNeeded")
                            + " signatures before voting starts. ", GOLD))
                    .append(TownService.button("[Candidates]", "/mayor candidates")).build();
            case VOTING_OPEN -> {
                List<?> c = (List<?>) d.get("candidates");
                yield Component.text()
                        .append(plain(c.isEmpty() ? "🗳 Voting is open, but nobody made the ballot. No mayor unless staff step in."
                                : "🗳 Voting for mayor is open for " + TownCalendar.left(Instant.ofEpochMilli(((Number) d.get("endsAt")).longValue()), Instant.now())
                                        + "! " + c.size() + " candidate"
                                        + (c.size() == 1 ? "" : "s") + " on the ballot. ", GOLD))
                        .append(c.isEmpty() ? Component.empty() : TownService.button("[Vote]", "/mayor candidates")).build();
            }
            case CANDIDATE_RUNNING -> Component.text()
                    .append(plain(name + " is running for mayor: \"" + d.get("slogan") + "\" ", ICE))
                    .append(TownService.button("[Sign]", "/mayor sign " + name)).build();
            case CANDIDATE_QUALIFIED -> plain("✔ " + name + " has enough signatures and is on the ballot!", GOLD);
            case RALLY -> Component.text()
                    .append(Component.text("📣 RALLY ", GOLD, TextDecoration.BOLD))
                    .append(Component.text(name + ": ", GOLD).decoration(TextDecoration.BOLD, false))
                    .append(Component.text(String.valueOf(d.get("message")), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                    .append(Component.text(" (vote " + name + ")", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)
                            .clickEvent(ClickEvent.suggestCommand("/mayor vote " + name)))
                    .build();
            case MAYOR_ELECTED -> {
                if (Boolean.TRUE.equals(d.get("appointed"))) {
                    yield plain("👑 " + name + " was made mayor by staff.", GOLD);
                }
                if (Boolean.TRUE.equals(d.get("runnerUp"))) {
                    yield plain("👑 " + name + ", runner-up of the last election, takes over as mayor!", GOLD);
                }
                yield plain("👑 " + name + (Boolean.TRUE.equals(d.get("reelected")) ? " is re-elected" : " is the new Mayor of Veto")
                        + " with " + d.get("votes") + " votes!", GOLD);
            }
            case NO_MAYOR -> plain("Nobody won the election. Veto has no mayor this month, so every new rule goes live.", ICE);
            case MAYOR_LEFT -> switch (String.valueOf(d.get("why"))) {
                case "recalled" -> plain(name + " has been recalled by the people!", NamedTextColor.RED);
                case "term_end" -> plain(name + "'s term as mayor is over.", ICE);
                default -> plain(name + " is no longer mayor.", ICE);
            };
            case MAYOR_ANNOUNCE -> Component.text()
                    .append(Component.text("👑 Mayor " + name + ": ", GOLD, TextDecoration.BOLD))
                    .append(Component.text(String.valueOf(d.get("message")), NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                    .build();
            case MAYOR_TAX -> plain("Mayor " + name + " set the auction house tax to " + d.get("percent") + "%.", ICE);
            case RECALL_STARTED -> Component.text()
                    .append(plain("⚠ " + d.get("by") + " started a recall petition against Mayor " + d.get("mayor") + ". "
                            + d.get("needed") + " signatures start a recall vote. ", NamedTextColor.RED))
                    .append(TownService.button("[Sign]", "/recall sign")).build();
            case RECALL_VOTING -> Component.text()
                    .append(plain("⚠ Recall vote against Mayor " + d.get("mayor") + " is open for 48h! " + d.get("yesPercent")
                            + "% yes removes them. ", NamedTextColor.RED))
                    .append(TownService.button("[Yes]", "/recall yes")).append(Component.space())
                    .append(TownService.button("[No]", "/recall no")).build();
            case RECALL_RESULT -> {
                if (Boolean.TRUE.equals(d.get("removed"))) {
                    yield plain("The recall passed: " + d.get("yes") + " yes, " + d.get("no") + " no.", NamedTextColor.RED);
                }
                if ("not_enough_signatures".equals(d.get("why"))) {
                    yield plain("The recall petition ran out of time (" + d.get("signatures") + "/" + d.get("needed") + ").", ICE);
                }
                yield plain("The mayor survives the recall: " + d.get("yes") + " yes, " + d.get("no") + " no.", ICE);
            }
            case SUGGESTION_APPROVED -> Component.text()
                    .append(plain("💡 Rule idea #" + d.get("id") + " \"" + name + "\" by " + d.get("by") + " is up for votes. ", ICE))
                    .append(TownService.button("[Vote]", "/laws vote " + d.get("id"))).build();
            case PAY, SUGGESTION_NEW, SUGGESTION_REJECTED -> null;
        };
    }

    private static NamedTextColor kindColour(Map<String, Object> d) {
        return TownRule.BAD.equals(d.get("kind")) ? NamedTextColor.RED : NamedTextColor.GREEN;
    }

    private static Component plain(String text, net.kyori.adventure.text.format.TextColor colour) {
        return Component.text(text, colour).decoration(TextDecoration.BOLD, false);
    }
}
