package net.sneakycharactermanager.paper.storage;

import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class DatabaseOperationsTest {
    @Test void expiredOperationCannotIssueFollowupCreationAfterLateInitialization() throws Exception {
        CompletableFuture<Integer> initialization = new CompletableFuture<>();
        SqlStoreTest.Api api = new SqlStoreTest.Api() {
            @Override public CompletableFuture<Integer> execute(String sql, List<?> args) {
                statements.add(sql); return initialization;
            }
        };
        api.migrated.complete(2);
        SqlStore store = new SqlStore(api, 5);
        DatabaseOperations operations = new DatabaseOperations(store, url -> CompletableFuture.completedFuture("hash"));
        var future = operations.run(new CharacterRequest.Create("owner"), "Name", System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(10));
        Thread.sleep(30);
        initialization.complete(1);
        assertThrows(CompletionException.class, future::join);
        assertEquals(1, api.statements.stream().filter(sql -> sql.contains("INSERT INTO scm.characters")).count());
    }
    @Test void listPreservesInsertionOrderFiltersDisabledAndKeepsMissingSkinReference() {
        SqlStoreTest.Api api = new SqlStoreTest.Api(); api.migrated.complete(2);
        SqlStore store = new SqlStore(api, 5);
        api.rows = List.of(row("second", true, "missing"), row("first", false, ""), row("third", true, ""));
        DatabaseOperations operations = new DatabaseOperations(store, url -> CompletableFuture.completedFuture("hash"));
        var events = operations.run(new CharacterRequest.ListCharacters("owner", "requester"), "Name").join();
        var listed = (DatabaseOperations.Listed)events.getFirst();
        assertEquals(List.of("second", "third"), listed.characters().stream().map(CharacterView::id).toList());
        assertEquals("missing", listed.characters().getFirst().skinId());
        assertEquals("", listed.characters().getFirst().skin());
    }
    @Test void titleCreationReturnsCanonicalWinnerNotAttemptedDisplay() {
        SqlStoreTest.Api api = new SqlStoreTest.Api(); api.migrated.complete(2);
        SqlStore store = new SqlStore(api, 5);
        api.rows = List.of(Map.of("code", "captain", "display", "Winner"));
        DatabaseOperations operations = new DatabaseOperations(store, url -> CompletableFuture.completedFuture("hash"));
        var events = operations.run(new CharacterRequest.CreateTitle("admin", "target", "CAPTAIN", "Loser"), "").join();
        var result = (DatabaseOperations.TitleCreated)events.getLast();
        assertEquals("Winner", result.display());
        assertEquals("captain", result.code());
    }
    @Test void rejectedSkinUrlResolvesAsRejectedButTransientFailureStaysError() {
        SqlStoreTest.Api api = new SqlStoreTest.Api(); api.migrated.complete(2);
        SqlStore store = new SqlStore(api, 5);
        api.rows = List.of();
        var rejected = new DatabaseOperations(store, url -> CompletableFuture.failedFuture(new CompletionException(
                new net.sneakycharactermanager.proxy.common.SkinFetchException(
                        net.sneakycharactermanager.proxy.common.SkinFetchException.Reason.ADDRESS_NOT_PUBLIC, "test"))))
                .run(new CharacterRequest.ResolveSkin("p", "r", "http://internal.test/a.png", false), "").join();
        assertEquals("REJECTED", ((DatabaseOperations.Resolved)rejected.getFirst()).status());
        var failed = new DatabaseOperations(store, url -> CompletableFuture.failedFuture(
                new net.sneakycharactermanager.proxy.common.SkinFetchException(
                        net.sneakycharactermanager.proxy.common.SkinFetchException.Reason.TIMEOUT, "test")))
                .run(new CharacterRequest.ResolveSkin("p", "r", "http://slow.test/a.png", false), "").join();
        assertEquals("ERROR", ((DatabaseOperations.Resolved)failed.getFirst()).status());
    }
    @Test void jimmyCantBeRenamedOrDeletedButKeepsOtherEdits() {
        String owner = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
        String jimmy = net.sneakycharactermanager.common.JimmyCharacter.id(owner);
        assertTrue(DatabaseOperations.jimmyLocked(new CharacterRequest.Update(owner, jimmy, 2, new Object[]{"Bob"})));
        assertTrue(DatabaseOperations.jimmyLocked(new CharacterRequest.Update(owner, jimmy, 3, new Object[]{false})));
        assertFalse(DatabaseOperations.jimmyLocked(new CharacterRequest.Update(owner, jimmy, 7, new Object[]{"title"})));
        assertFalse(DatabaseOperations.jimmyLocked(new CharacterRequest.Update(owner, "other", 2, new Object[]{"Bob"})));
    }
    private Map<String,Object> row(String id, boolean enabled, String skinId) {
        return Map.of("character_id", id, "enabled", enabled, "name", id, "skin_id", skinId);
    }
}
