package com.pruefstein.agent.auth;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class TokenStoreTest
{
	/**
	 * A native image runs static initialisers at build time, so a path built
	 * once pointed every installed binary at the build runner's home. The path
	 * has to follow {@code user.home} as it is when the agent runs.
	 */
	@Test
	void theCredentialsFileFollowsTheHomeDirectoryAtTheTimeOfAsking()
	{
		String original = System.getProperty("user.home");
		try
		{
			System.setProperty("user.home", "/home/somebody-else");

			assertEquals(Path.of("/home/somebody-else/.config/pruefstein/credentials.json"),
				TokenStore.credentialsFile());
		}
		finally
		{
			System.setProperty("user.home", original);
		}
	}

	/**
	 * The file carries a refresh token, so nobody but the person who logged in
	 * may read it.
	 */
	@Test
	void shouldWriteCredentialsReadableByOwnerOnlyWhenFileIsNew(@TempDir Path home) throws Exception
	{
		// given
		String original = System.getProperty("user.home");
		System.setProperty("user.home", home.toString());
		try
		{
			// when
			tokenStore().save(credentials());

			// then
			assertEquals("rw-------",
				PosixFilePermissions.toString(Files.getPosixFilePermissions(TokenStore.credentialsFile())));
		}
		finally
		{
			System.setProperty("user.home", original);
		}
	}

	/**
	 * Agents before this wrote the file with the umask's permissions; the next
	 * save has to close such a file rather than keep what it finds.
	 */
	@Test
	void shouldCloseCredentialsToOthersWhenExistingFileIsWorldReadable(@TempDir Path home) throws Exception
	{
		// given
		String original = System.getProperty("user.home");
		System.setProperty("user.home", home.toString());
		try
		{
			Path file = TokenStore.credentialsFile();
			Files.createDirectories(file.getParent());
			Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-r--r--")));

			// when
			tokenStore().save(credentials());

			// then
			assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
		}
		finally
		{
			System.setProperty("user.home", original);
		}
	}

	private static TokenStore tokenStore()
	{
		TokenStore store = new TokenStore();
		store.objectMapper = new ObjectMapper().findAndRegisterModules();
		return store;
	}

	private static Credentials credentials()
	{
		return new Credentials("http://localhost:8080", "http://localhost:8180/realms/pruefstein",
			"pruefstein-web", "openid offline_access", "tok", "ref", Instant.now().plusSeconds(300));
	}
}
