package io.github.drizefrize0.vetocore.town;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything the town remembers. Saved to town.json with Gson, so: plain fields, times in epoch millis. */
public final class TownState {

    public String month;
    public Mayor mayor;
    public int vetoesUsed;
    public int taxPercent;
    public String lastPayDate;
    public List<RuleEntry> rules = new ArrayList<>();
    public List<Integer> drawnSlots = new ArrayList<>();
    public List<String> lastMonthRules = new ArrayList<>();
    /** rule id -> uuid of the mayor who vetoed it. It stays out of the draw while that mayor is in office. */
    public Map<String, String> vetoedBy = new LinkedHashMap<>();
    public String phaseAnnounced;
    /** The launch election has started and its votes are not counted yet. */
    public boolean launchElectionOpen;
    public Map<String, Candidate> candidates = new LinkedHashMap<>();
    /** voter uuid -> candidate uuid */
    public Map<String, String> votes = new LinkedHashMap<>();
    /** Last election's result, best first (uuid, name). Used when a recall hands the office to the runner-up. */
    public List<Candidate> lastResults = new ArrayList<>();
    public Recall recall;
    public long recallCooldownUntil;
    public List<Suggestion> suggestions = new ArrayList<>();
    public int nextSuggestionId = 1;
    /** "uuid:action" -> epoch millis of last use, for mayor cooldowns (announce, weather, time). */
    public Map<String, Long> cooldowns = new LinkedHashMap<>();

    public static final class Mayor {
        public String uuid;
        public String name;
        public long since;
        public int termsInRow;

        public Mayor() {
        }

        public Mayor(String uuid, String name, long since, int termsInRow) {
            this.uuid = uuid;
            this.name = name;
            this.since = since;
            this.termsInRow = termsInRow;
        }
    }

    public static final class RuleEntry {
        public String id;
        public String name;
        public String description;
        public String kind;
        public String effect;
        public List<String> startCommands = new ArrayList<>();
        public List<String> endCommands = new ArrayList<>();
        /** upcoming (in the veto window), active, vetoed */
        public String status;
        public long announcedAt;
        public long liveAt;
        public String suggestedBy;
    }

    public static final class Candidate {
        public String uuid;
        public String name;
        public String slogan = "";
        public List<String> signers = new ArrayList<>();
        public long since;
        public long lastRally;
        public int votes;

        public Candidate() {
        }

        public Candidate(String uuid, String name) {
            this.uuid = uuid;
            this.name = name;
        }
    }

    public static final class Recall {
        /** petition, voting */
        public String phase;
        public String mayorUuid;
        public long endsAt;
        public List<String> signers = new ArrayList<>();
        public List<String> yes = new ArrayList<>();
        public List<String> no = new ArrayList<>();
    }

    public static final class Suggestion {
        public int id;
        public String name;
        public String description;
        public String byUuid;
        public String byName;
        /** pending, approved, rejected, used */
        public String status;
        public String kind;
        public String effect = "";
        public List<String> votes = new ArrayList<>();
        public long createdAt;
    }
}
