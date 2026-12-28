package com.raviranjan.os.service.ai;

import com.raviranjan.os.dto.showcase.PublicPortfolioDto;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Server-side off-topic guardrail for public Ask AI (Phase 20).
 * Classifier-free heuristic, applied BEFORE any provider call so
 * off-topic questions never spend the owner's key:
 *
 * - Allow: questions about the owner/portfolio (projects, skills,
 *   experience, education, contact, resume, availability, ...),
 *   mentions of the owner's name / project titles / skills from the
 *   published snapshot, greetings, and short follow-ups.
 * - Refuse: clearly general requests (math, news, weather, general
 *   knowledge, unrelated code writing, essays/poems/recipes, ...) and
 *   anything with no portfolio signal at all.
 *
 * The model system prompt repeats the same rule as a second layer.
 */
public final class PortfolioTopicGuard {

    private PortfolioTopicGuard() {}

    public static String refusal(String ownerFirstName) {
        String who = ownerFirstName != null && !ownerFirstName.isBlank()
                ? ownerFirstName : "this person";
        return "I can only answer questions about " + who + "'s portfolio — "
                + "their projects, skills, experience, education, or how to contact them. "
                + "Try asking about a project or their background.";
    }

    private static final Pattern MATH = Pattern.compile(
            "(\\d\\s*[-+*/x×=]\\s*\\d)|\\b(calculate|compute|solve|equation|integral|derivative|square root|factorial|percentage of)\\b");
    private static final Pattern OFF_TOPIC = Pattern.compile(
            "\\b(weather|forecast|news|headline|stock price|share price|bitcoin|crypto price|"
            + "football|cricket score|match score|movie|song|lyrics|recipe|cook|joke|poem|"
            + "write (a|an|me)? ?(story|essay|poem|letter|email to|code|function|program|script)|"
            + "capital of|president of|prime minister of|who (invented|discovered|wrote)|"
            + "history of|translate|homework|assignment|exam answer|lottery|horoscope|"
            + "photosynthesis|quantum|gravity|evolution|world war|recipe for)\\b");
    private static final Pattern CODE_TASK = Pattern.compile(
            "\\b(write|debug|fix|generate|create)\\b[^.?!]{0,40}\\b(code|function|program|script|algorithm|query|regex)\\b");
    private static final Pattern PORTFOLIO = Pattern.compile(
            "\\b(project|projects|portfolio|skill|skills|experience|education|resume|cv|"
            + "contact|hire|hiring|available|availability|background|career|work|job|role|"
            + "company|companies|github|linkedin|tech stack|technolog|built|build|developed|"
            + "achievement|certification|article|blog|writing|research|lab experiment|dsa|"
            + "leetcode|degree|college|university|school|location|based|relocat|remote|"
            + "freelance|internship|notice period|join|start date|salary|expertise|proficient|"
            + "strength|weakness|contribution|open source|repository|demo|social|email|"
            + "summary|introduce|about (him|her|them|you|yourself)|who is|who are you|"
            + "your name|his name|her name|their name|qualification|tools|framework|"
            + "programming language|years of|current focus|looking for|opportunit)\\w*\\b");
    private static final Pattern GREETING = Pattern.compile(
            "^(hi|hello|hey|namaste|thanks|thank you|ok|okay|great|nice|cool|bye|good (morning|afternoon|evening))[!. ]*$");
    private static final Pattern FOLLOW_UP = Pattern.compile(
            "^(tell me more|explain( that| it| this)?( more| further)?|more details?|"
            + "elaborate|continue|go on|why|how( does| did| is| was)?( it| that| this| he| she| they)?( work)?|"
            + "what else|and then|details? please|expand on that)[?.! ]*$");

    /**
     * @param question visitor message
     * @param snapshot published payload (name/project/skill vocabulary)
     * @param hasHistory true when the client sent prior turns (follow-ups)
     */
    public static boolean isOnTopic(String question, PublicPortfolioDto snapshot,
                                    boolean hasHistory) {
        if (question == null || question.isBlank()) return false;
        String q = question.trim().toLowerCase(Locale.ROOT);

        if (GREETING.matcher(q).matches()) return true;
        if (FOLLOW_UP.matcher(q).matches()) return true;
        if (hasHistory && q.split("\\s+").length <= 8
                && (q.contains(" it") || q.contains(" that") || q.contains(" this")
                        || q.startsWith("and ") || q.startsWith("what about"))) {
            return true;
        }

        boolean portfolioSignal = PORTFOLIO.matcher(q).find()
                || mentionsSnapshotVocabulary(q, snapshot);

        // Clearly general requests are refused even with a stray keyword,
        // unless the question is explicitly about the owner/portfolio.
        boolean ownerFramed = Pattern.compile(
                        "\\b(his|her|their|he|she|they|him|them)\\b").matcher(q).find()
                || q.contains("portfolio")
                || mentionsOwnerName(q, snapshot);
        if (MATH.matcher(q).find() && !ownerFramed) return false;
        if ((OFF_TOPIC.matcher(q).find() || CODE_TASK.matcher(q).find())
                && !ownerFramed) {
            return false;
        }
        if (CODE_TASK.matcher(q).find() && !q.contains("project")) return false;

        return portfolioSignal;
    }

    private static boolean mentionsOwnerName(String q, PublicPortfolioDto snapshot) {
        if (snapshot == null || snapshot.profile() == null
                || snapshot.profile().fullName() == null) return false;
        for (String token : snapshot.profile().fullName().toLowerCase(Locale.ROOT)
                .split("[^a-z0-9]+")) {
            if (token.length() >= 3 && containsWord(q, token)) return true;
        }
        return false;
    }

    /** Project titles and skill names from the published snapshot. */
    private static boolean mentionsSnapshotVocabulary(String q, PublicPortfolioDto snapshot) {
        if (snapshot == null) return false;
        if (mentionsOwnerName(q, snapshot)) return true;
        Set<String> phrases = new HashSet<>();
        if (snapshot.projects() != null) {
            snapshot.projects().forEach(p -> {
                if (p.title() != null) phrases.add(p.title().toLowerCase(Locale.ROOT));
            });
        }
        if (snapshot.skills() != null) {
            snapshot.skills().forEach(s -> {
                if (s.name() != null) phrases.add(s.name().toLowerCase(Locale.ROOT));
            });
        }
        for (String phrase : phrases) {
            if (phrase.length() >= 3 && q.contains(phrase)) {
                // A bare skill name ("What is React?") is general knowledge;
                // it counts only with portfolio framing.
                boolean framed = PORTFOLIO.matcher(q).find()
                        || q.contains("know") || q.contains("experience")
                        || q.contains("use") || q.contains("used")
                        || q.contains("explain") || q.contains("tell")
                        || q.contains("about") || mentionsOwnerName(q, snapshot);
                if (framed) return true;
            }
        }
        return false;
    }

    private static boolean containsWord(String text, String word) {
        return Pattern.compile("\\b" + Pattern.quote(word) + "\\b").matcher(text).find();
    }

    /** First name for the refusal message; never throws. */
    public static String firstName(PublicPortfolioDto snapshot) {
        if (snapshot == null || snapshot.profile() == null
                || snapshot.profile().fullName() == null
                || snapshot.profile().fullName().isBlank()) return null;
        return List.of(snapshot.profile().fullName().trim().split("\\s+")).get(0);
    }
}
