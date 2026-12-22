package me.remag501.core.internal.ability;

import me.remag501.core.api.ability.AbilityDisplay;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbilityStateTest {

    private static void assertValidExp(float progress) {
        assertTrue(progress >= 0f && progress <= 1f, "not a valid XP bar value: " + progress);
    }

    @Test
    void ultimateWithZeroMaxChargeHasValidProgress() {
        AbilityState state = new AbilityState("ult", 0.0, AbilityDisplay.XP_BAR);

        assertValidExp(state.getBarProgress());
    }

    @Test
    void stacksWithZeroRefillHaveValidProgress() {
        AbilityState state = new AbilityState("dash", 2, Duration.ZERO, AbilityDisplay.XP_BAR);
        state.consumeStack();

        assertValidExp(state.getBarProgress());
    }

    @Test
    void ultimateProgressIsChargeOverMax() {
        AbilityState state = new AbilityState("ult", 100.0, AbilityDisplay.XP_BAR);
        state.addCharge(50);

        assertEquals(0.5f, state.getBarProgress(), 1e-6);
    }
}
