package org.alexdev.kepler.game.wordfilter;

import org.alexdev.kepler.dao.mysql.WordfilterDao;
import org.alexdev.kepler.game.player.Player;
import org.alexdev.kepler.util.config.GameConfiguration;

import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class WordfilterManager {
    private static WordfilterManager instance;
    private final Pattern pattern;

    public WordfilterManager() {
        List<String> words = WordfilterDao.getBadWords();
        words.removeIf(String::isBlank); // an empty alternative would match everywhere

        // Longest words first, so "asshole" wins over "ass"
        this.pattern = words.isEmpty() ? null : Pattern.compile(words.stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .map(Pattern::quote)
                .collect(Collectors.joining("|")), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    /**
     * Filter sentence, if wordfilter is enabled.
     *
     * @param sentence the sentence to filter
     * @return the filtered sentence
     */
    public static String filterSentence(String sentence) {
        Pattern pattern = getInstance().pattern;

        if (pattern == null || !GameConfiguration.getInstance().getBoolean("wordfilter.enabled")) {
            return sentence;
        }

        return pattern.matcher(sentence).replaceAll(Matcher.quoteReplacement(GameConfiguration.getInstance().getString("wordfilter.word.replacement", "bobba")));
    }

    /**
     * Filter sentence for a receiver, only if the receiver has the wordfilter enabled (users.wordfilter_enabled).
     *
     * @param receiver the player who will read the sentence
     * @param sentence the sentence to filter
     * @return the filtered sentence
     */
    public static String filterSentence(Player receiver, String sentence) {
        return receiver.getDetails().isWordFilterEnabled() ? filterSentence(sentence) : sentence;
    }

    /**
     * Get the {@link WordfilterManager} instance
     *
     * @return the wordfilter manager instance
     */
    public static WordfilterManager getInstance() {
        if (instance == null) {
            instance = new WordfilterManager();
        }

        return instance;
    }

    /**
     * Reloads the singleton for the {@link WordfilterManager}.
     */
    public static void reset() {
        instance = new WordfilterManager();
    }
}
