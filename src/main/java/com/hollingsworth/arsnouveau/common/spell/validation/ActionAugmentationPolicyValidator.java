package com.hollingsworth.arsnouveau.common.spell.validation;

import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.SpellValidationError;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandSpells;

import java.util.List;

/**
 * Spell validation that enforces the augmentation limits per action (cast method or effect) set out in the configuration.
 */
public class ActionAugmentationPolicyValidator extends SpellPhraseValidator {
    private final boolean crafting;

    /**
     * @param crafting true when a spell is being written, where going over a limit turns it into a grand spell.
     *                 When casting, limits are only lifted for a grand spell that is being spoken.
     */
    public ActionAugmentationPolicyValidator(boolean crafting) {
        this.crafting = crafting;
    }

    @Override
    protected void validatePhrase(SpellPhrase phrase, List<SpellValidationError> errors) {
        // No validation of augments without the effect present
        AbstractSpellPart action = phrase.getAction();
        boolean lifted = crafting ? GrandSpells.isEnabled() : GrandSpells.isChanting();
        if (action != null) {
            phrase.getAugmentPositionMap().forEach((augmentTag, augments) -> {
                int limit = action.getAugmentLimit(augmentTag);
                // A limit of 0 means the augment is not allowed at all
                if (augments.size() > limit && !(lifted && limit > 0)) {
                    // Iterate, but skip until the limit, then mark the rest.
                    for (int i = limit; i < augments.size(); i++) {
                        errors.add(new ActionAugmentationPolicyValidationError(
                                augments.get(i).position,
                                augments.get(i).spellPart,
                                action,
                                limit
                        ));
                    }
                }
            });
        }
    }

    private static class ActionAugmentationPolicyValidationError extends BaseSpellValidationError {
        public ActionAugmentationPolicyValidationError(int position, AbstractAugment augment, AbstractSpellPart action, int limit) {
            super(
                    position,
                    augment,
                    limit <= 0 ? "action_augmentation_policy.zero" : "action_augmentation_policy",
                    action,
                    augment
            );
        }
    }
}
