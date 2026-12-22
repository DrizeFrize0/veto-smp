package io.github.drizefrize0.vetocore.town;

import io.github.drizefrize0.vetocore.town.TownCalendar.Phase;
import io.github.drizefrize0.vetocore.town.TownState.Candidate;
import io.github.drizefrize0.vetocore.town.TownState.Mayor;
import io.github.drizefrize0.vetocore.town.TownState.Recall;
import io.github.drizefrize0.vetocore.town.TownState.RuleEntry;
import io.github.drizefrize0.vetocore.town.TownState.Suggestion;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The mayor system (jado's core concept, 5 + 8 Dec 2026). Pure Java with no Minecraft in it, so it's unit
 * tested: {@link TownService} feeds it the time, players and settings, and acts on the {@link Happening}s.
 *
 * <ul>
 *   <li>Each month a mayor is elected. Running needs 5 signatures (days 22-25), then everyone votes (26-end).</li>
 *   <li>The launch month can have one extra election ({@link TownCalendar.LaunchElection}), so it has a mayor too.</li>
 *   <li>A new rule is announced every week (good or bad). It goes live after 48h unless the mayor vetoes it.
 *       The mayor has 2 vetoes a month. All rules end with the month.</li>
 *   <li>Players can suggest rules. Staff approve them, players vote, and the top one is one of the month's rules.</li>
 *   <li>10 signatures start a recall vote. 60% yes removes the mayor and the election's runner-up takes over.</li>
 * </ul>
 * Data keys starting with "_" (console commands to run) are for {@link TownService} only and never sent to Discord.
 * Every method is synchronized: commands run on the main thread, the Discord API on its own threads.
 */
public final class Town {

    public record Settings(TownCalendar.Settings calendar, int vetoesPerMonth, int signaturesNeeded, int signaturesPerPlayer,
                           long minPlayMinutes, int maxTermsInRow, Duration rallyCooldown,
                           int recallSignatures, Duration recallPetition, Duration recallVote, int recallYesPercent,
                           Duration recallCooldown, LocalTime payTime, long payAmount, int maxTaxPercent,
                           int suggestionSlot, int suggestionVotesPerPlayer, List<TownRule> pool) {
    }

    /** What a player action did: a message for them, and anything to announce. */
    public record Outcome(boolean ok, String message, List<Happening> happenings) {

        static Outcome fail(String message) {
            return new Outcome(false, message, List.of());
        }

        static Outcome ok(String message, Happening... happenings) {
            return new Outcome(true, message, List.of(happenings));
        }
    }

    /** A player, as the town needs them: who, and how long they've played (to stop fresh alts voting). */
    public record Citizen(String uuid, String name, long playMinutes) {
    }

    public static final int MAX_SLOGAN = 60;
    static final Duration STALE_DRAW = Duration.ofDays(3);
    public static final int MAX_RALLY = 120;
    public static final int MAX_RULE_NAME = 40;
    public static final int MAX_RULE_TEXT = 140;

    private final Supplier<Settings> settings;
    private final Random random;
    private TownState state;

    public Town(TownState state, Supplier<Settings> settings, Random random) {
        this.state = state == null ? new TownState() : state;
        this.settings = settings;
        this.random = random;
    }

    public synchronized TownState state() {
        return state;
    }

    // ---- The clock ------------------------------------------------------------------------------

    /** Runs every half minute: month change, election phases, new rules, rules going live, recalls, pay. */
    public synchronized List<Happening> tick(Instant now) {
        Settings s = settings.get();
        List<Happening> out = new ArrayList<>();
        YearMonth month = TownCalendar.month(now, s.calendar().zone());
        if (state.month == null) {
            state.month = month.toString();
        } else if (!state.month.equals(month.toString())) {
            newMonth(now, month, s, out);
        }
        if (TownCalendar.launchElection(now, s.calendar())) {
            state.launchElectionOpen = true;
        } else if (state.launchElectionOpen) {
            countElection(now, month, s, out);
        }
        announcePhase(now, s, out);
        drawRules(now, month, s, out);
        for (RuleEntry rule : state.rules) {
            if ("upcoming".equals(rule.status) && rule.liveAt <= now.toEpochMilli()) {
                rule.status = "active";
                Map<String, Object> data = ruleJson(rule);
                data.put("_commands", List.copyOf(rule.startCommands));
                out.add(happening(Happening.Type.RULE_LIVE, data));
            }
        }
        tickRecall(now, s, out);
        ZonedDateTime local = now.atZone(s.calendar().zone());
        String today = local.toLocalDate().toString();
        if (state.mayor != null && s.payAmount() > 0 && !local.toLocalTime().isBefore(s.payTime()) && !today.equals(state.lastPayDate)) {
            state.lastPayDate = today;
            out.add(happening(Happening.Type.PAY, Map.of("uuid", state.mayor.uuid, "name", state.mayor.name, "amount", s.payAmount())));
        }
        return out;
    }

    private void newMonth(Instant now, YearMonth month, Settings s, List<Happening> out) {
        List<Map<String, Object>> ended = state.rules.stream().filter(r -> "active".equals(r.status)).map(Town::ruleJson).toList();
        if (!state.rules.isEmpty()) {
            List<String> commands = state.rules.stream().filter(r -> "active".equals(r.status))
                    .flatMap(r -> r.endCommands.stream()).toList();
            out.add(happening(Happening.Type.RULES_EXPIRED, Map.of("rules", ended, "_commands", commands)));
        }
        state.lastMonthRules = state.rules.stream().map(r -> r.id).collect(Collectors.toCollection(ArrayList::new));
        state.rules = new ArrayList<>();
        state.drawnSlots = new ArrayList<>();
        countElection(now, month, s, out);
        state.month = month.toString();
    }

    /** The winner becomes mayor and the next election starts empty. At the month's end, and after the launch election. */
    private void countElection(Instant now, YearMonth month, Settings s, List<Happening> out) {
        state.launchElectionOpen = false;
        // Count the election. Only candidates with enough signatures were on the ballot.
        List<Candidate> ballot = qualified(s);
        ballot.forEach(c -> c.votes = (int) state.votes.values().stream().filter(c.uuid::equals).count());
        ballot.sort(Comparator.comparingInt((Candidate c) -> c.votes).reversed()
                .thenComparing(Comparator.comparingInt((Candidate c) -> c.signers.size()).reversed())
                .thenComparingLong(c -> c.since));
        Mayor old = state.mayor;
        Candidate winner = ballot.isEmpty() || ballot.get(0).votes == 0 ? null : ballot.get(0);
        List<Map<String, Object>> results = ballot.stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", c.name);
            m.put("uuid", c.uuid);
            m.put("votes", c.votes);
            return m;
        }).toList();
        if (old != null && (winner == null || !winner.uuid.equals(old.uuid))) {
            out.add(happening(Happening.Type.MAYOR_LEFT, Map.of("uuid", old.uuid, "name", old.name, "why", "term_end")));
        }
        if (winner == null) {
            state.mayor = null;
            out.add(happening(Happening.Type.NO_MAYOR, Map.of("month", month.toString(), "results", results)));
        } else {
            boolean again = old != null && old.uuid.equals(winner.uuid);
            state.mayor = new Mayor(winner.uuid, winner.name, now.toEpochMilli(), again ? old.termsInRow + 1 : 1);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("uuid", winner.uuid);
            data.put("name", winner.name);
            data.put("votes", winner.votes);
            data.put("reelected", again);
            data.put("results", results);
            data.put("month", month.toString());
            out.add(happening(Happening.Type.MAYOR_ELECTED, data));
        }
        if (state.mayor == null || old == null || !state.mayor.uuid.equals(old.uuid)) {
            state.taxPercent = 0;
            state.vetoedBy.clear();
        }
        state.lastResults = ballot;
        state.candidates = new LinkedHashMap<>();
        state.votes = new LinkedHashMap<>();
        state.vetoesUsed = 0;
        state.recall = null;
    }

    private void announcePhase(Instant now, Settings s, List<Happening> out) {
        Phase phase = TownCalendar.phase(now, s.calendar());
        String key = state.month + ":" + phase.key;
        if (phase == Phase.NONE || key.equals(state.phaseAnnounced)) {
            return;
        }
        state.phaseAnnounced = key;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("endsAt", TownCalendar.phaseEnds(now, s.calendar()).toEpochMilli());
        if (phase == Phase.SIGNATURES) {
            data.put("signaturesNeeded", s.signaturesNeeded());
            out.add(happening(Happening.Type.NOMINATIONS_OPEN, data));
        } else {
            data.put("candidates", qualified(s).stream().map(c -> Map.of("name", c.name, "slogan", c.slogan)).toList());
            out.add(happening(Happening.Type.VOTING_OPEN, data));
        }
    }

    private void drawRules(Instant now, YearMonth month, Settings s, List<Happening> out) {
        List<Instant> draws = TownCalendar.ruleDraws(month, s.calendar());
        for (int slot = 0; slot < draws.size(); slot++) {
            Instant at = draws.get(slot);
            if (now.isBefore(at) || state.drawnSlots.contains(slot)) {
                continue;
            }
            state.drawnSlots.add(slot);
            if (Duration.between(at, now).compareTo(STALE_DRAW) > 0) {
                continue; // the server was off (or VetoCore is new): don't dump a pile of old rules at once
            }
            RuleEntry rule = pick(slot, s);
            if (rule == null) {
                continue;
            }
            rule.status = "upcoming";
            rule.announcedAt = now.toEpochMilli();
            rule.liveAt = now.plus(s.calendar().vetoWindow()).toEpochMilli();
            state.rules.add(rule);
            out.add(happening(Happening.Type.RULE_ANNOUNCED, ruleJson(rule)));
        }
    }

    /** The rule for a weekly slot: the top player suggestion in its slot, otherwise a random one from the pool. */
    private RuleEntry pick(int slot, Settings s) {
        if (slot == s.suggestionSlot() - 1) {
            Optional<Suggestion> top = state.suggestions.stream()
                    .filter(x -> "approved".equals(x.status) && !x.votes.isEmpty())
                    .max(Comparator.comparingInt((Suggestion x) -> x.votes.size()).thenComparingInt(x -> -x.id));
            if (top.isPresent()) {
                Suggestion x = top.get();
                x.status = "used";
                RuleEntry rule = new RuleEntry();
                rule.id = "player_" + x.id;
                rule.name = x.name;
                rule.description = x.description;
                rule.kind = x.kind;
                rule.effect = x.effect == null ? "" : x.effect;
                rule.suggestedBy = x.byName;
                return rule;
            }
        }
        Set<String> taken = state.rules.stream().map(r -> r.id).collect(Collectors.toSet());
        String mayor = state.mayor == null ? null : state.mayor.uuid;
        List<TownRule> open = s.pool().stream()
                .filter(r -> !taken.contains(r.id()))
                .filter(r -> mayor == null || !mayor.equals(state.vetoedBy.get(r.id())))
                .toList();
        if (open.isEmpty()) {
            return null;
        }
        // Prefer rules that weren't on last month, and alternate good and bad so each month is a mix.
        List<TownRule> fresh = open.stream().filter(r -> !state.lastMonthRules.contains(r.id())).toList();
        List<TownRule> choices = fresh.isEmpty() ? open : fresh;
        String lastKind = state.rules.isEmpty() ? null : state.rules.get(state.rules.size() - 1).kind;
        if (lastKind != null) {
            List<TownRule> other = choices.stream().filter(r -> !r.kind().equals(lastKind)).toList();
            if (!other.isEmpty()) {
                choices = other;
            }
        }
        TownRule chosen = choices.get(random.nextInt(choices.size()));
        RuleEntry rule = new RuleEntry();
        rule.id = chosen.id();
        rule.name = chosen.name();
        rule.description = chosen.description();
        rule.kind = chosen.kind();
        rule.effect = chosen.effect();
        rule.startCommands = new ArrayList<>(chosen.startCommands());
        rule.endCommands = new ArrayList<>(chosen.endCommands());
        return rule;
    }

    private void tickRecall(Instant now, Settings s, List<Happening> out) {
        Recall r = state.recall;
        if (r == null || now.toEpochMilli() < r.endsAt) {
            return;
        }
        state.recall = null;
        state.recallCooldownUntil = now.plus(s.recallCooldown()).toEpochMilli();
        if ("petition".equals(r.phase)) {
            out.add(happening(Happening.Type.RECALL_RESULT, Map.of("removed", false, "why", "not_enough_signatures",
                    "signatures", r.signers.size(), "needed", s.recallSignatures())));
            return;
        }
        int total = r.yes.size() + r.no.size();
        boolean removed = state.mayor != null && state.mayor.uuid.equals(r.mayorUuid)
                && total >= s.recallSignatures() && r.yes.size() * 100 >= s.recallYesPercent() * total;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("removed", removed);
        data.put("why", removed ? "voted_out" : total < s.recallSignatures() ? "too_few_votes" : "kept");
        data.put("yes", r.yes.size());
        data.put("no", r.no.size());
        data.put("yesPercent", s.recallYesPercent());
        out.add(happening(Happening.Type.RECALL_RESULT, data));
        if (!removed) {
            return;
        }
        Mayor gone = state.mayor;
        out.add(happening(Happening.Type.MAYOR_LEFT, Map.of("uuid", gone.uuid, "name", gone.name, "why", "recalled")));
        state.mayor = null;
        state.taxPercent = 0;
        state.vetoedBy.clear();
        state.lastResults.stream().filter(c -> !c.uuid.equals(gone.uuid)).findFirst().ifPresentOrElse(next -> {
            state.mayor = new Mayor(next.uuid, next.name, now.toEpochMilli(), 1);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("uuid", next.uuid);
            m.put("name", next.name);
            m.put("votes", next.votes);
            m.put("reelected", false);
            m.put("runnerUp", true);
            m.put("month", state.month);
            out.add(happening(Happening.Type.MAYOR_ELECTED, m));
        }, () -> out.add(happening(Happening.Type.NO_MAYOR, Map.of("month", state.month, "results", List.of()))));
    }

    // ---- Elections ------------------------------------------------------------------------------

    public synchronized Outcome run(Citizen who, String slogan, Instant now) {
        Settings s = settings.get();
        if (TownCalendar.phase(now, s.calendar()) != Phase.SIGNATURES) {
            return Outcome.fail("Nominations are closed. " + whenNominations(now, s));
        }
        if (state.candidates.containsKey(who.uuid())) {
            return Outcome.fail("You're already running. Get signatures with /mayor sign " + who.name() + ".");
        }
        if (who.playMinutes() < s.minPlayMinutes()) {
            return Outcome.fail(playtimeMessage(s, "run for mayor"));
        }
        if (s.maxTermsInRow() > 0 && state.mayor != null && state.mayor.uuid.equals(who.uuid())
                && state.mayor.termsInRow >= s.maxTermsInRow()) {
            return Outcome.fail("You've been mayor " + state.mayor.termsInRow + " months in a row. Sit this election out.");
        }
        Candidate c = new Candidate(who.uuid(), who.name());
        c.slogan = clean(slogan, MAX_SLOGAN);
        c.since = now.toEpochMilli();
        state.candidates.put(c.uuid, c);
        return Outcome.ok("You're running for mayor! Get " + s.signaturesNeeded() + " players to type /mayor sign " + who.name()
                        + " before voting opens.",
                happening(Happening.Type.CANDIDATE_RUNNING, Map.of("name", c.name, "uuid", c.uuid, "slogan", c.slogan,
                        "needed", s.signaturesNeeded())));
    }

    public synchronized Outcome withdraw(Citizen who) {
        if (state.candidates.remove(who.uuid()) == null) {
            return Outcome.fail("You're not running.");
        }
        state.votes.values().removeIf(who.uuid()::equals);
        return Outcome.ok("You've dropped out of the election.");
    }

    public synchronized Outcome sign(Citizen who, String candidateName, Instant now) {
        Settings s = settings.get();
        if (TownCalendar.phase(now, s.calendar()) != Phase.SIGNATURES) {
            return Outcome.fail("Signatures are only collected during nominations. " + whenNominations(now, s));
        }
        Candidate c = candidate(candidateName);
        if (c == null) {
            return Outcome.fail("Nobody called " + candidateName + " is running. See /mayor candidates.");
        }
        if (c.uuid.equals(who.uuid())) {
            return Outcome.fail("You can't sign your own nomination.");
        }
        if (c.signers.contains(who.uuid())) {
            return Outcome.fail("You already signed for " + c.name + ".");
        }
        if (who.playMinutes() < s.minPlayMinutes()) {
            return Outcome.fail(playtimeMessage(s, "sign"));
        }
        long signed = state.candidates.values().stream().filter(x -> x.signers.contains(who.uuid())).count();
        if (signed >= s.signaturesPerPlayer()) {
            return Outcome.fail("You can sign for " + s.signaturesPerPlayer() + " candidate" + (s.signaturesPerPlayer() == 1 ? "" : "s")
                    + " at most, and you already have.");
        }
        c.signers.add(who.uuid());
        int have = c.signers.size();
        if (have == s.signaturesNeeded()) {
            return Outcome.ok("You signed for " + c.name + ". That's enough: they're on the ballot!",
                    happening(Happening.Type.CANDIDATE_QUALIFIED, Map.of("name", c.name, "uuid", c.uuid, "slogan", c.slogan)));
        }
        return Outcome.ok("You signed for " + c.name + " (" + have + "/" + s.signaturesNeeded() + ").");
    }

    public synchronized Outcome slogan(Citizen who, String slogan) {
        Candidate c = state.candidates.get(who.uuid());
        if (c == null) {
            return Outcome.fail("You're not running. /mayor run <slogan> during nominations.");
        }
        c.slogan = clean(slogan, MAX_SLOGAN);
        return Outcome.ok("Slogan set: " + c.slogan);
    }

    public synchronized Outcome rally(Citizen who, String message, Instant now) {
        Settings s = settings.get();
        Candidate c = state.candidates.get(who.uuid());
        if (c == null) {
            return Outcome.fail("Only candidates can hold a rally.");
        }
        String text = clean(message, MAX_RALLY);
        if (text.isEmpty()) {
            return Outcome.fail("Say something: /mayor rally <message>");
        }
        long next = c.lastRally + s.rallyCooldown().toMillis();
        if (c.lastRally > 0 && now.toEpochMilli() < next) {
            return Outcome.fail("Your next rally is in " + TownCalendar.left(Instant.ofEpochMilli(next), now) + ".");
        }
        c.lastRally = now.toEpochMilli();
        return Outcome.ok("Rally sent to everyone.",
                happening(Happening.Type.RALLY, Map.of("name", c.name, "uuid", c.uuid, "message", text, "slogan", c.slogan)));
    }

    public synchronized Outcome vote(Citizen who, String candidateName, Instant now) {
        Settings s = settings.get();
        if (TownCalendar.phase(now, s.calendar()) != Phase.VOTING) {
            return Outcome.fail(TownCalendar.phase(now, s.calendar()) == Phase.SIGNATURES
                    ? "Voting opens in " + TownCalendar.left(TownCalendar.phaseEnds(now, s.calendar()), now) + "."
                    : "There's no vote right now. " + whenNominations(now, s));
        }
        Candidate c = candidate(candidateName);
        if (c == null || c.signers.size() < s.signaturesNeeded()) {
            return Outcome.fail(candidateName + " isn't on the ballot. See /mayor candidates.");
        }
        if (who.playMinutes() < s.minPlayMinutes()) {
            return Outcome.fail(playtimeMessage(s, "vote"));
        }
        String previous = state.votes.put(who.uuid(), c.uuid);
        if (c.uuid.equals(previous)) {
            return Outcome.ok("You already voted for " + c.name + ".");
        }
        return Outcome.ok(previous == null ? "You voted for " + c.name + ". You can change it until voting closes."
                : "Vote changed to " + c.name + ".");
    }

    /** Candidates with enough signatures. Vote counts are only filled in when the election closes. */
    public synchronized List<Candidate> qualified() {
        return qualified(settings.get());
    }

    private List<Candidate> qualified(Settings s) {
        return state.candidates.values().stream().filter(c -> c.signers.size() >= s.signaturesNeeded())
                .collect(Collectors.toCollection(ArrayList::new));
    }

    public synchronized int votesFor(String candidateUuid) {
        return (int) state.votes.values().stream().filter(candidateUuid::equals).count();
    }

    private Candidate candidate(String name) {
        if (name == null) {
            return null;
        }
        return state.candidates.values().stream().filter(c -> c.name.equalsIgnoreCase(name.trim()) || c.uuid.equals(name.trim()))
                .findFirst().orElse(null);
    }

    // ---- The mayor ------------------------------------------------------------------------------

    public synchronized boolean isMayor(String uuid) {
        return state.mayor != null && state.mayor.uuid.equals(uuid);
    }

    public synchronized int vetoesLeft() {
        return Math.max(0, settings.get().vetoesPerMonth() - state.vetoesUsed);
    }

    public synchronized Outcome veto(Citizen who, String ruleId, Instant now) {
        if (!isMayor(who.uuid())) {
            return Outcome.fail("Only the mayor can veto rules.");
        }
        RuleEntry rule = state.rules.stream().filter(r -> r.id.equalsIgnoreCase(ruleId) || r.name.equalsIgnoreCase(ruleId))
                .findFirst().orElse(null);
        if (rule == null) {
            return Outcome.fail("No rule called " + ruleId + " this month. See /veto.");
        }
        if (!"upcoming".equals(rule.status)) {
            return Outcome.fail(rule.name + " is already " + rule.status + ". You can only veto a rule in its first "
                    + settings.get().calendar().vetoWindow().toHours() + " hours.");
        }
        if (vetoesLeft() <= 0) {
            return Outcome.fail("You've used both vetoes this month.");
        }
        state.vetoesUsed++;
        rule.status = "vetoed";
        state.vetoedBy.put(rule.id, who.uuid());
        Map<String, Object> data = ruleJson(rule);
        data.put("mayor", who.name());
        data.put("vetoesLeft", vetoesLeft());
        return Outcome.ok("Vetoed " + rule.name + ". " + vetoesLeft() + " veto" + (vetoesLeft() == 1 ? "" : "es") + " left this month.",
                happening(Happening.Type.RULE_VETOED, data));
    }

    public synchronized Outcome setTax(Citizen who, int percent) {
        int max = settings.get().maxTaxPercent();
        if (!isMayor(who.uuid())) {
            return Outcome.fail("Only the mayor sets the tax.");
        }
        if (percent < 0 || percent > max) {
            return Outcome.fail("The tax can be 0-" + max + "%.");
        }
        state.taxPercent = percent;
        return Outcome.ok("Auction house tax set to " + percent + "%. You get it on every sale.",
                happening(Happening.Type.MAYOR_TAX, Map.of("name", who.name(), "percent", percent)));
    }

    public synchronized int taxPercent() {
        return state.mayor == null ? 0 : state.taxPercent;
    }

    /** Mayor-only action with a cooldown (announce, weather, time). Uses it up when allowed. */
    public synchronized Outcome mayorAction(Citizen who, String action, Duration cooldown, Instant now) {
        if (!isMayor(who.uuid())) {
            return Outcome.fail("Only the mayor can do that.");
        }
        String key = who.uuid() + ":" + action;
        Long last = state.cooldowns.get(key);
        if (last != null && now.toEpochMilli() < last + cooldown.toMillis()) {
            return Outcome.fail("You can do that again in " + TownCalendar.left(Instant.ofEpochMilli(last + cooldown.toMillis()), now) + ".");
        }
        state.cooldowns.put(key, now.toEpochMilli());
        return Outcome.ok("");
    }

    // ---- Recall ---------------------------------------------------------------------------------

    public synchronized Outcome recallSign(Citizen who, Instant now) {
        Settings s = settings.get();
        if (state.mayor == null) {
            return Outcome.fail("There's no mayor to recall.");
        }
        if (isMayor(who.uuid())) {
            return Outcome.fail("You can't sign a recall against yourself.");
        }
        if (TownCalendar.phase(now, s.calendar()) == Phase.VOTING) {
            return Outcome.fail("The election is already on. Vote them out with /mayor vote.");
        }
        if (who.playMinutes() < s.minPlayMinutes()) {
            return Outcome.fail(playtimeMessage(s, "sign a recall"));
        }
        Recall r = state.recall;
        List<Happening> out = new ArrayList<>();
        if (r == null) {
            if (now.toEpochMilli() < state.recallCooldownUntil) {
                return Outcome.fail("A recall just failed. The next one can start in "
                        + TownCalendar.left(Instant.ofEpochMilli(state.recallCooldownUntil), now) + ".");
            }
            r = new Recall();
            r.phase = "petition";
            r.mayorUuid = state.mayor.uuid;
            r.endsAt = now.plus(s.recallPetition()).toEpochMilli();
            state.recall = r;
            out.add(happening(Happening.Type.RECALL_STARTED, Map.of("by", who.name(), "mayor", state.mayor.name,
                    "needed", s.recallSignatures(), "endsAt", r.endsAt)));
        } else if (!"petition".equals(r.phase)) {
            return Outcome.fail("The recall vote is already on: /recall yes or /recall no.");
        }
        if (r.signers.contains(who.uuid())) {
            return Outcome.fail("You already signed the recall (" + r.signers.size() + "/" + s.recallSignatures() + ").");
        }
        r.signers.add(who.uuid());
        if (r.signers.size() >= s.recallSignatures()) {
            r.phase = "voting";
            r.endsAt = now.plus(s.recallVote()).toEpochMilli();
            r.yes.addAll(r.signers);
            out.add(happening(Happening.Type.RECALL_VOTING, Map.of("mayor", state.mayor.name, "endsAt", r.endsAt,
                    "yesPercent", s.recallYesPercent())));
            return new Outcome(true, "You signed. That's enough: the recall vote is open! Your signature counts as a yes.", out);
        }
        return new Outcome(true, "You signed the recall (" + r.signers.size() + "/" + s.recallSignatures() + ").", out);
    }

    public synchronized Outcome recallVote(Citizen who, boolean yes, Instant now) {
        Settings s = settings.get();
        Recall r = state.recall;
        if (r == null || !"voting".equals(r.phase)) {
            return Outcome.fail("There's no recall vote right now. Start one with /recall sign.");
        }
        if (isMayor(who.uuid())) {
            return Outcome.fail("The mayor can't vote in their own recall.");
        }
        if (who.playMinutes() < s.minPlayMinutes()) {
            return Outcome.fail(playtimeMessage(s, "vote"));
        }
        r.yes.remove(who.uuid());
        r.no.remove(who.uuid());
        (yes ? r.yes : r.no).add(who.uuid());
        return Outcome.ok("You voted " + (yes ? "YES, remove the mayor" : "NO, keep the mayor") + ". Now "
                + r.yes.size() + " yes, " + r.no.size() + " no.");
    }

    // ---- Rule suggestions -----------------------------------------------------------------------

    public synchronized Outcome suggest(Citizen who, String name, String description, Instant now) {
        Settings s = settings.get();
        String n = clean(name, MAX_RULE_NAME);
        String d = clean(description, MAX_RULE_TEXT);
        if (n.length() < 3) {
            return Outcome.fail("Give the rule a name: /laws suggest <name> | <what it does>");
        }
        if (who.playMinutes() < s.minPlayMinutes()) {
            return Outcome.fail(playtimeMessage(s, "suggest rules"));
        }
        if (state.suggestions.stream().anyMatch(x -> x.byUuid.equals(who.uuid()) && "pending".equals(x.status))) {
            return Outcome.fail("You already have a suggestion waiting for staff. Wait for that one first.");
        }
        Suggestion x = new Suggestion();
        x.id = state.nextSuggestionId++;
        x.name = n;
        x.description = d;
        x.byUuid = who.uuid();
        x.byName = who.name();
        x.status = "pending";
        x.kind = TownRule.GOOD;
        x.createdAt = now.toEpochMilli();
        state.suggestions.add(x);
        return Outcome.ok("Sent to staff (#" + x.id + "). Once approved, everyone can vote on it with /laws.",
                happening(Happening.Type.SUGGESTION_NEW, suggestionJson(x)));
    }

    public synchronized Outcome moderate(int id, boolean approve, String kind, String effect, String staff) {
        Suggestion x = suggestion(id);
        if (x == null || !"pending".equals(x.status)) {
            return Outcome.fail("No pending suggestion #" + id + ".");
        }
        x.status = approve ? "approved" : "rejected";
        x.kind = TownRule.BAD.equalsIgnoreCase(kind) ? TownRule.BAD : TownRule.GOOD;
        x.effect = effect == null ? "" : effect;
        Map<String, Object> data = suggestionJson(x);
        data.put("staff", staff);
        return Outcome.ok((approve ? "Approved" : "Rejected") + " #" + id + ": " + x.name,
                happening(approve ? Happening.Type.SUGGESTION_APPROVED : Happening.Type.SUGGESTION_REJECTED, data));
    }

    /** Votes for an approved suggestion, or takes the vote back if already given. */
    public synchronized Outcome suggestionVote(Citizen who, int id) {
        Settings s = settings.get();
        Suggestion x = suggestion(id);
        if (x == null || !"approved".equals(x.status)) {
            return Outcome.fail("No open suggestion #" + id + ". See /laws.");
        }
        if (x.votes.remove(who.uuid())) {
            return Outcome.ok("Took your vote back from #" + id + ".");
        }
        if (who.playMinutes() < s.minPlayMinutes()) {
            return Outcome.fail(playtimeMessage(s, "vote"));
        }
        long used = state.suggestions.stream().filter(y -> "approved".equals(y.status) && y.votes.contains(who.uuid())).count();
        if (used >= s.suggestionVotesPerPlayer()) {
            return Outcome.fail("You've used all " + s.suggestionVotesPerPlayer() + " suggestion votes. Click one again to take it back.");
        }
        x.votes.add(who.uuid());
        return Outcome.ok("Voted for #" + id + " " + x.name + " (" + x.votes.size() + " votes). The top one becomes a rule.");
    }

    public synchronized List<Suggestion> suggestions(String status) {
        return state.suggestions.stream().filter(x -> x.status.equals(status))
                .sorted(Comparator.comparingInt((Suggestion x) -> x.votes.size()).reversed().thenComparingInt(x -> x.id)).toList();
    }

    private Suggestion suggestion(int id) {
        return state.suggestions.stream().filter(x -> x.id == id).findFirst().orElse(null);
    }

    // ---- Staff tools ----------------------------------------------------------------------------

    public synchronized List<Happening> appoint(String uuid, String name, Instant now) {
        List<Happening> out = new ArrayList<>();
        if (state.mayor != null) {
            out.add(happening(Happening.Type.MAYOR_LEFT, Map.of("uuid", state.mayor.uuid, "name", state.mayor.name, "why", "staff")));
        }
        state.mayor = new Mayor(uuid, name, now.toEpochMilli(), 1);
        state.taxPercent = 0;
        state.vetoedBy.clear();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("uuid", uuid);
        m.put("name", name);
        m.put("votes", 0);
        m.put("reelected", false);
        m.put("appointed", true);
        m.put("month", state.month);
        out.add(happening(Happening.Type.MAYOR_ELECTED, m));
        return out;
    }

    public synchronized List<Happening> removeMayor() {
        if (state.mayor == null) {
            return List.of();
        }
        Mayor gone = state.mayor;
        state.mayor = null;
        state.taxPercent = 0;
        state.recall = null;
        return List.of(happening(Happening.Type.MAYOR_LEFT, Map.of("uuid", gone.uuid, "name", gone.name, "why", "staff")));
    }

    /** Announces the next rule now, outside the weekly slots (testing, or after an event). */
    public synchronized List<Happening> drawNow(Instant now) {
        Settings s = settings.get();
        RuleEntry rule = pick(-1, s);
        if (rule == null) {
            return List.of();
        }
        rule.status = "upcoming";
        rule.announcedAt = now.toEpochMilli();
        rule.liveAt = now.plus(s.calendar().vetoWindow()).toEpochMilli();
        state.rules.add(rule);
        return List.of(happening(Happening.Type.RULE_ANNOUNCED, ruleJson(rule)));
    }

    /** Ends a rule early (staff). Returns it so its end commands can run, or null. */
    public synchronized RuleEntry endRule(String id) {
        RuleEntry rule = state.rules.stream().filter(r -> r.id.equalsIgnoreCase(id)).findFirst().orElse(null);
        if (rule != null) {
            state.rules.remove(rule);
        }
        return rule;
    }

    // ---- Reading --------------------------------------------------------------------------------

    public synchronized List<RuleEntry> rules() {
        return List.copyOf(state.rules);
    }

    public synchronized Set<String> activeEffects() {
        return state.rules.stream().filter(r -> "active".equals(r.status) && r.effect != null && !r.effect.isBlank())
                .map(r -> r.effect).collect(Collectors.toSet());
    }

    /** Everything, for GET /api/town (the bot and the website). Shape agreed with the website thread. */
    public synchronized Map<String, Object> snapshot(Instant now, boolean withPending) {
        Settings s = settings.get();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("month", state.month);
        if (state.mayor == null) {
            out.put("mayor", null);
        } else {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", state.mayor.name);
            m.put("uuid", state.mayor.uuid);
            m.put("since", state.mayor.since);
            m.put("termsInRow", state.mayor.termsInRow);
            m.put("vetoesLeft", vetoesLeft());
            m.put("vetoesMax", s.vetoesPerMonth());
            m.put("taxPercent", state.taxPercent);
            out.put("mayor", m);
        }
        Phase phase = TownCalendar.phase(now, s.calendar());
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("phase", phase.key);
        e.put("endsAt", TownCalendar.phaseEnds(now, s.calendar()).toEpochMilli());
        e.put("signaturesNeeded", s.signaturesNeeded());
        e.put("candidates", state.candidates.values().stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", c.name);
            m.put("uuid", c.uuid);
            m.put("slogan", c.slogan);
            m.put("signatures", c.signers.size());
            m.put("qualified", c.signers.size() >= s.signaturesNeeded());
            m.put("votes", votesFor(c.uuid));
            return m;
        }).toList());
        e.put("totalVotes", state.votes.size());
        out.put("election", e);
        Map<String, Object> r = new LinkedHashMap<>();
        Recall recall = state.recall;
        r.put("active", recall != null);
        r.put("needed", s.recallSignatures());
        r.put("yesPercent", s.recallYesPercent());
        if (recall != null) {
            r.put("phase", recall.phase);
            r.put("signatures", recall.signers.size());
            r.put("yes", recall.yes.size());
            r.put("no", recall.no.size());
            r.put("endsAt", recall.endsAt);
        } else {
            r.put("signatures", 0);
            r.put("cooldownUntil", state.recallCooldownUntil);
        }
        out.put("recall", r);
        out.put("rules", state.rules.stream().map(Town::ruleJson).toList());
        out.put("suggestions", suggestions("approved").stream().map(Town::suggestionJson).toList());
        if (withPending) {
            out.put("pending", suggestions("pending").stream().map(Town::suggestionJson).toList());
        }
        return out;
    }

    static Map<String, Object> ruleJson(RuleEntry rule) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rule.id);
        m.put("name", rule.name);
        m.put("description", rule.description);
        m.put("kind", rule.kind);
        m.put("status", rule.status);
        m.put("announcedAt", rule.announcedAt);
        m.put("liveAt", rule.liveAt);
        if (rule.suggestedBy != null) {
            m.put("suggestedBy", rule.suggestedBy);
        }
        return m;
    }

    static Map<String, Object> suggestionJson(Suggestion x) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", x.id);
        m.put("name", x.name);
        m.put("description", x.description);
        m.put("by", x.byName);
        m.put("kind", x.kind);
        m.put("votes", x.votes.size());
        m.put("status", x.status);
        return m;
    }

    private static Happening happening(Happening.Type type, Map<String, Object> data) {
        return new Happening(type, data);
    }

    private static String playtimeMessage(Settings s, String what) {
        long h = s.minPlayMinutes() / 60;
        long m = s.minPlayMinutes() % 60;
        return "You need " + (h > 0 ? h + "h" + (m > 0 ? " " + m + "m" : "") : m + "m") + " of playtime to " + what + ".";
    }

    private static String whenNominations(Instant now, Settings s) {
        Phase phase = TownCalendar.phase(now, s.calendar());
        return phase == Phase.NONE ? "Nominations open in " + TownCalendar.left(TownCalendar.phaseEnds(now, s.calendar()), now) + "." : "";
    }

    /** One line of plain text: no colour codes, no control characters. */
    static String clean(String text, int max) {
        if (text == null) {
            return "";
        }
        String t = text.replaceAll("\\p{Cntrl}", " ").replace('§', ' ').replaceAll("\\s+", " ").trim();
        return t.length() > max ? t.substring(0, max).trim() : t;
    }

}
