package net.sneakycharactermanager.common;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class JimmyCharacterTest {

    @Test
    void idIsFixedPerAccountAndDiffersBetweenAccounts() {
        String a = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", b = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb";
        assertEquals(JimmyCharacter.id(a), JimmyCharacter.id(a));
        assertEquals(JimmyCharacter.id(a), JimmyCharacter.id(a.toUpperCase()));
        assertEquals(JimmyCharacter.id(a), JimmyCharacter.id(UUID.fromString(a)));
        assertNotEquals(JimmyCharacter.id(a), JimmyCharacter.id(b));
        assertDoesNotThrow(() -> UUID.fromString(JimmyCharacter.id(a)));
    }

    @Test
    void onlyTheAccountsOwnJimmyIsJimmy() {
        String a = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", b = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb";
        assertTrue(JimmyCharacter.is(a, JimmyCharacter.id(a)));
        assertFalse(JimmyCharacter.is(b, JimmyCharacter.id(a)));
        assertFalse(JimmyCharacter.is(a, UUID.randomUUID().toString()));
        assertFalse(JimmyCharacter.is((String) null, JimmyCharacter.id(a)));
        assertFalse(JimmyCharacter.is(a, null));
    }

    @Test
    void anyJimmyIsRecognisedWithoutItsOwner() {
        assertTrue(JimmyCharacter.isAnyJimmy(JimmyCharacter.id("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa")));
        assertFalse(JimmyCharacter.isAnyJimmy(UUID.randomUUID().toString()));
        assertFalse(JimmyCharacter.isAnyJimmy("not-a-uuid"));
        assertFalse(JimmyCharacter.isAnyJimmy(null));
    }

    @Test
    void jimmySkinMatchesHttpAndHttps() {
        assertTrue(JimmyCharacter.isJimmySkin(JimmyCharacter.SKIN_URL));
        assertTrue(JimmyCharacter.isJimmySkin(JimmyCharacter.SKIN_URL.replace("http:", "https:")));
        assertFalse(JimmyCharacter.isJimmySkin("http://textures.minecraft.net/texture/abc"));
        assertFalse(JimmyCharacter.isJimmySkin(null));
    }
}
