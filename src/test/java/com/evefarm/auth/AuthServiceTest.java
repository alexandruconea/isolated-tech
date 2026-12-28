package com.evefarm.auth;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.TokenDao;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.TokenRecord;
import com.evefarm.util.Browser;
import com.evefarm.util.TokenCipher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private static final String LOGGED_IN = "access";

    private final EveSsoClient eve = mock(EveSsoClient.class);
    private final JwtValidator jwt = mock(JwtValidator.class);
    private final List<URI> opened = new ArrayList<>();
    private final Database data = new Database(":memory:");
    private CharacterDao savedCharacters;
    private String state;

    @BeforeEach
    void setUp() {
        MigrationRunner.run(data);
        savedCharacters = new CharacterDao(data);
    }

    @Test
    void concurrentCallersShareOneTokenRefreshPerCharacter() throws Exception {
        long characterId = 42L;
        CharacterDao characters = mock(CharacterDao.class);
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        JwtValidator jwt = mock(JwtValidator.class);
        AuthService service = new AuthService(characters, tokens, sso, jwt, Runnable::run);

        List<Thread> callers = new CopyOnWriteArrayList<>();
        when(tokens.find(characterId)).thenReturn(Optional.of(TokenRecord.active("old-refresh")));
        when(sso.refreshAccessToken(any(), eq("old-refresh"))).thenAnswer(invocation -> {
            awaitTheOtherCallerBlocked(callers);
            return new TokenResponse("new-access", "new-refresh", 3600);
        });
        when(tokens.saveRefreshedLogin(characterId, "new-refresh")).thenReturn(true);

        try (var executor = Executors.newFixedThreadPool(2)) {
            Callable<String> caller = () -> {
                callers.add(Thread.currentThread());
                return service.getValidAccessToken(characterId);
            };
            var first = executor.submit(caller);
            var second = executor.submit(caller);

            assertEquals("new-access", first.get(5, TimeUnit.SECONDS));
            assertEquals("new-access", second.get(5, TimeUnit.SECONDS));
        }

        verify(sso, times(1)).refreshAccessToken(any(), eq("old-refresh"));
        verify(tokens, times(1)).saveRefreshedLogin(characterId, "new-refresh");
    }

    private static void awaitTheOtherCallerBlocked(List<Thread> callers) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (callers.size() < 2 || callers.stream()
                .filter(thread -> thread != Thread.currentThread())
                .noneMatch(thread -> thread.getState() == Thread.State.BLOCKED)) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("the second caller never waited for the first refresh");
            }
            Thread.sleep(5);
        }
    }

    @Test
    void aLoginEveNoLongerAcceptsAsksToAddTheCharacterAgain() {
        long characterId = 2124165849L;
        CharacterDao characters = mock(CharacterDao.class);
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(characters, tokens, sso, mock(JwtValidator.class),
                Runnable::run);
        when(characters.listAll()).thenReturn(List.of(
                new EveCharacter(characterId, "Malpais Legate", List.of(), Instant.EPOCH)));
        when(tokens.find(characterId)).thenReturn(Optional.of(TokenRecord.active("revoked")));
        when(sso.refreshAccessToken(any(), eq("revoked"))).thenThrow(new LoginRejectedException());

        LoginExpiredException error = assertThrows(LoginExpiredException.class,
                () -> service.getValidAccessToken(characterId));

        assertEquals("Add Malpais Legate again (File > Characters... > Add Character...) - EVE no longer accepts "
                + "its login.", error.getMessage());
        verify(tokens).markLoginRejected(characterId);
        verify(tokens, never()).saveRefreshedLogin(anyLong(), any());
    }

    @Test
    void aLoginEveRejectedIsNotSentToEveAgain() {
        long characterId = 2124165849L;
        CharacterDao characters = mock(CharacterDao.class);
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(characters, tokens, sso, mock(JwtValidator.class),
                Runnable::run);
        when(characters.listAll()).thenReturn(List.of(
                new EveCharacter(characterId, "Malpais Legate", List.of(), Instant.EPOCH)));
        when(tokens.find(characterId)).thenReturn(Optional.of(TokenRecord.rejected()));

        assertThrows(LoginExpiredException.class, () -> service.getValidAccessToken(characterId));

        verify(sso, never()).refreshAccessToken(any(), any());
    }

    @Test
    void aCharacterRemovedDuringARefreshDoesNotGetATokenBack() {
        long characterId = 42L;
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(mock(CharacterDao.class), tokens, sso, mock(JwtValidator.class),
                Runnable::run);
        when(tokens.find(characterId)).thenReturn(Optional.of(TokenRecord.active("refresh")));
        when(sso.refreshAccessToken(any(), eq("refresh"))).thenReturn(new TokenResponse("new-access", "next", 1199));
        when(tokens.saveRefreshedLogin(characterId, "next")).thenReturn(false);

        assertThrows(IllegalStateException.class, () -> service.getValidAccessToken(characterId));
        assertThrows(IllegalStateException.class, () -> service.getValidAccessToken(characterId),
                "the access token of a removed character isn't kept either");
        verify(sso, times(2)).revokeRefreshToken(OAuthConfig.DEFAULT, "next");
    }

    @Test
    void aCharacterRemovedJustAfterItsRefreshIsSavedDoesNotKeepAToken() {
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(mock(CharacterDao.class), tokens, sso, mock(JwtValidator.class),
                Runnable::run);
        when(tokens.find(42L)).thenReturn(Optional.of(TokenRecord.active("refresh")));
        when(sso.refreshAccessToken(any(), eq("refresh"))).thenReturn(new TokenResponse("access", "refresh", 1199));
        when(tokens.saveRefreshedLogin(42L, "refresh")).thenAnswer(saved -> {
            service.removeCharacter(42L);
            return true;
        });
        service.getValidAccessToken(42L);

        when(tokens.find(42L)).thenReturn(Optional.empty());
        assertThrows(NoLoginException.class, () -> service.getValidAccessToken(42L));
    }

    @Test
    void aRefreshWithoutANewRefreshTokenKeepsTheOldOne() {
        long characterId = 42L;
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(mock(CharacterDao.class), tokens, sso, mock(JwtValidator.class),
                Runnable::run);
        when(tokens.find(characterId)).thenReturn(Optional.of(TokenRecord.active("kept-refresh")));
        when(sso.refreshAccessToken(any(), eq("kept-refresh"))).thenReturn(new TokenResponse("new-access", null, 1199));
        when(tokens.saveRefreshedLogin(characterId, "kept-refresh")).thenReturn(true);

        assertEquals("new-access", service.getValidAccessToken(characterId));

        verify(tokens).saveRefreshedLogin(characterId, "kept-refresh");
    }

    @Test
    void tokensNeverShowUpWhenPrinted() {
        String record = TokenRecord.active("refresh-secret").toString();
        String response = new TokenResponse("access-secret", "refresh-secret", 1199).toString();

        assertFalse(record.contains("secret"), record);
        assertFalse(response.contains("secret"), response);
        assertEquals("TokenResponse[expiresIn=1199]", response);
    }

    @Test
    void anAccessTokenIsKeptInMemoryUntilItExpires() {
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(mock(CharacterDao.class), tokens, sso, mock(JwtValidator.class),
                Runnable::run);
        when(tokens.find(42L)).thenReturn(Optional.of(TokenRecord.active("refresh")));
        when(sso.refreshAccessToken(any(), eq("refresh"))).thenReturn(new TokenResponse("access", "refresh", 1199));
        when(tokens.saveRefreshedLogin(42L, "refresh")).thenReturn(true);

        assertEquals("access", service.getValidAccessToken(42L));
        assertEquals("access", service.getValidAccessToken(42L));

        verify(sso, times(1)).refreshAccessToken(any(), any());
        verify(tokens, times(1)).find(42L);
    }

    @Test
    void aShortLivedAccessTokenIsRefreshedAgain() {
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(mock(CharacterDao.class), tokens, sso, mock(JwtValidator.class),
                Runnable::run);
        when(tokens.find(42L)).thenReturn(Optional.of(TokenRecord.active("refresh")));
        when(sso.refreshAccessToken(any(), eq("refresh"))).thenReturn(new TokenResponse("access", "refresh", 30));
        when(tokens.saveRefreshedLogin(42L, "refresh")).thenReturn(true);

        service.getValidAccessToken(42L);
        service.getValidAccessToken(42L);

        verify(sso, times(2)).refreshAccessToken(any(), any());
    }

    @Test
    void aRemovedCharacterLosesItsLoginHereAndAtEve() {
        CharacterDao characters = mock(CharacterDao.class);
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(characters, tokens, sso, mock(JwtValidator.class),
                Runnable::run);
        when(tokens.find(42L)).thenReturn(Optional.of(TokenRecord.active("refresh")));
        when(sso.refreshAccessToken(any(), eq("refresh"))).thenReturn(new TokenResponse("access", "refresh", 1199));
        when(tokens.saveRefreshedLogin(42L, "refresh")).thenReturn(true);
        service.getValidAccessToken(42L);
        when(characters.remove(42L)).thenReturn(Optional.of("sealed refresh"));

        try (MockedStatic<TokenCipher> ignored = sealing()) {
            service.removeCharacter(42L);
        }

        InOrder order = inOrder(characters, sso);
        order.verify(characters).remove(42L);
        order.verify(sso).revokeRefreshToken(OAuthConfig.DEFAULT, "refresh");
        when(tokens.find(42L)).thenReturn(Optional.empty());
        assertThrows(NoLoginException.class, () -> service.getValidAccessToken(42L));
    }

    @Test
    void aCharacterIsRemovedEvenWhenEveCantEndItsLogin() {
        CharacterDao characters = mock(CharacterDao.class);
        TokenDao tokens = mock(TokenDao.class);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(characters, tokens, sso, mock(JwtValidator.class), Runnable::run);
        when(characters.remove(1L)).thenReturn(Optional.of("sealed refresh"));
        when(characters.remove(2L)).thenReturn(Optional.empty());
        when(characters.remove(3L)).thenReturn(Optional.of("sealed on another computer"));
        doThrow(new IllegalStateException("EVE SSO request failed: HTTP 401")).when(sso)
                .revokeRefreshToken(any(), any());

        try (MockedStatic<TokenCipher> cipher = sealing()) {
            cipher.when(() -> TokenCipher.decrypt("sealed on another computer"))
                    .thenThrow(new IllegalStateException("The key was made on another computer"));
            service.removeCharacter(1L);
            service.removeCharacter(2L);
            service.removeCharacter(3L);
        }

        verify(characters).remove(1L);
        verify(characters).remove(2L);
        verify(characters).remove(3L);
        verify(sso, times(1)).revokeRefreshToken(any(), any());
    }

    @Test
    void aLoginRefreshedJustBeforeItsCharacterIsRemovedIsTheOneThatEnds() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        CharacterDao characters = spy(new CharacterDao(database));
        TokenDao tokens = new TokenDao(database);
        EveSsoClient sso = mock(EveSsoClient.class);
        AuthService service = new AuthService(characters, tokens, sso, mock(JwtValidator.class), Runnable::run);
        characters.upsert(42L, "Malpais Legate", List.of(), null);
        try (MockedStatic<TokenCipher> ignored = sealing()) {
            tokens.saveLogin(42L, "old");
            doAnswer(removal -> {
                tokens.saveRefreshedLogin(42L, "new");
                return removal.callRealMethod();
            }).when(characters).remove(42L);

            service.removeCharacter(42L);
        }

        verify(sso).revokeRefreshToken(OAuthConfig.DEFAULT, "new");
        assertFalse(tokens.hasTokens());
    }

    private CharacterIdentity login(AuthService service, boolean corporation) throws IOException {
        when(eve.buildAuthorizeUrl(eq(OAuthConfig.DEFAULT), anyString(), anyString(), any())).thenAnswer(call -> {
            List<String> scopes = call.getArgument(3);
            return URI.create("https://login.eveonline.com/?state=" + call.getArgument(1) + "&scopes=" + scopes.size());
        });
        when(eve.exchangeAuthorizationCode(eq(OAuthConfig.DEFAULT), eq("code"), anyString()))
                .thenReturn(new TokenResponse(LOGGED_IN, "refresh", 1199));
        try (MockedStatic<TokenCipher> ignored = sealing();
             MockedStatic<Browser> browser = mockStatic(Browser.class);
             MockedConstruction<LoopbackCallbackServer> ignoredToo = mockConstruction(LoopbackCallbackServer.class,
                     (server, made) -> {
                         assertEquals(OAuthConfig.DEFAULT.redirectPort(), made.arguments().getFirst());
                         state = (String) made.arguments().get(1);
                         when(server.awaitAuthorizationCode(anyLong(), any())).thenReturn("code");
                     })) {
            browser.when(() -> Browser.open(any(URI.class))).then(call -> opened.add(call.getArgument(0)));
            return service.startLoginFlow(corporation);
        }
    }

    @Test
    void aLoginSavesTheCharacterAndItsTokenIsReadyToUse() throws Exception {
        AuthService service = new AuthService(savedCharacters, new TokenDao(data), eve, jwt, Runnable::run);
        CharacterIdentity identity = new CharacterIdentity(42L, "Malpais Legate", List.of("esi-skills.read_skills.v1"),
                "owner");
        when(jwt.validate(LOGGED_IN, OAuthConfig.DEFAULT.clientId())).thenReturn(identity);

        assertEquals(identity, login(service, false));

        assertEquals(List.of(URI.create("https://login.eveonline.com/?state=" + state + "&scopes="
                + OAuthConfig.SCOPES.size())), opened);
        EveCharacter saved = savedCharacters.listAll().getFirst();
        assertEquals("Malpais Legate", saved.characterName());
        assertEquals(List.of("esi-skills.read_skills.v1"), saved.scopes());
        assertEquals(Optional.of("owner"), savedCharacters.findOwnerHash(42L));
        assertTrue(service.hasLogins());
        try (MockedStatic<TokenCipher> cipher = sealing()) {
            cipher.when(() -> TokenCipher.canReadHere("sealed refresh")).thenReturn(true);
            assertEquals(Set.of(), service.characterIdsNeedingLogin());
        }
        assertEquals(LOGGED_IN, service.getValidAccessToken(42L));
        verify(eve, never()).refreshAccessToken(any(), any());
    }

    @Test
    void aLoginForTheCorporationAsksForItsPagesToo() throws Exception {
        AuthService service = new AuthService(savedCharacters, new TokenDao(data), eve, jwt, Runnable::run);
        when(jwt.validate(anyString(), anyString())).thenReturn(new CharacterIdentity(42L, "Malpais Legate",
                List.of(), null));

        login(service, true);

        assertTrue(opened.getFirst().toString().endsWith("&scopes="
                + (OAuthConfig.SCOPES.size() + OAuthConfig.CORPORATION_SCOPES.size())), opened.toString());
    }

    @Test
    void aCharacterThatWasSoldIsNotMixedWithTheOneAddedBefore() throws Exception {
        AuthService service = new AuthService(savedCharacters, new TokenDao(data), eve, jwt, Runnable::run);
        savedCharacters.upsert(42L, "Malpais Legate", List.of("old"), "first owner");
        when(jwt.validate(anyString(), anyString())).thenReturn(new CharacterIdentity(42L, "Malpais Legate",
                List.of("new"), "second owner"));

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> login(service, false));

        assertTrue(error.getMessage().startsWith("'Malpais Legate' now belongs to a different EVE account"),
                error.getMessage());
        assertEquals(List.of("old"), savedCharacters.listAll().getFirst().scopes());
        assertFalse(service.hasLogins());
    }

    @Test
    void noLoginStartsWhenItsTokenCouldNotBeKeptSafe() {
        AuthService service = new AuthService(savedCharacters, new TokenDao(data), eve, jwt, Runnable::run);

        try (MockedStatic<TokenCipher> cipher = mockStatic(TokenCipher.class);
             MockedStatic<Browser> browser = mockStatic(Browser.class)) {
            cipher.when(TokenCipher::checkAvailable).thenThrow(new IllegalStateException("no safe place"));

            assertThrows(IllegalStateException.class, () -> service.startLoginFlow(false));

            browser.verifyNoInteractions();
        }
    }

    private static MockedStatic<TokenCipher> sealing() {
        MockedStatic<TokenCipher> cipher = mockStatic(TokenCipher.class);
        cipher.when(() -> TokenCipher.encrypt(anyString())).thenAnswer(call -> "sealed " + call.getArgument(0));
        cipher.when(() -> TokenCipher.decrypt(anyString()))
                .thenAnswer(call -> call.<String>getArgument(0).substring("sealed ".length()));
        return cipher;
    }
}
