package com.hollingsworth.arsnouveau.client.voice;

/**
 * A spoken phrase and the zero-based slot of the held caster that it casts.
 */
public record Incantation(String phrase, int slot) {
}
