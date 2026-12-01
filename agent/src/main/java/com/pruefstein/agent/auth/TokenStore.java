package com.pruefstein.agent.auth;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.slf4j.Logger;

import static org.slf4j.LoggerFactory.getLogger;

@ApplicationScoped
public class TokenStore
{
	/**
	 * Also read by {@code CredentialsConfigSource} before CDI exists, which is
	 * why the path is a static both can reach.
	 * <p>
	 * A method rather than a constant on purpose: a native-image build
	 * initialises static fields at build time, and a constant froze the home
	 * directory of the CI runner that built the binary — every login on a real
	 * machine then tried to write to {@code /Users/runner}.
	 */
	public static Path credentialsFile()
	{
		return Path.of(System.getProperty("user.home"), ".config", "pruefstein", "credentials.json");
	}

	private static final Logger LOG = getLogger(TokenStore.class);

	/**
	 * The file holds a refresh token, which is a login: whoever can read it can
	 * act as the person it was issued to. Left to the umask it came out
	 * readable by every account on the machine.
	 */
	private static final Set<PosixFilePermission> OWNER_ONLY = PosixFilePermissions.fromString("rw-------");

	@Inject
	ObjectMapper objectMapper;

	public Optional<Credentials> load()
	{
		Path file = credentialsFile();
		if (!Files.exists(file))
		{
			return Optional.empty();
		}
		try
		{
			return Optional.of(objectMapper.readValue(file.toFile(), Credentials.class));
		}
		catch (IOException e)
		{
			LOG.warn("Error while loading credentials", e);
			return Optional.empty();
		}
	}

	public void save(Credentials credentials)
	{
		Path file = credentialsFile();
		try
		{
			Files.createDirectories(file.getParent());
			restrictToOwner(file);
			objectMapper.writeValue(file.toFile(), credentials);
		}
		catch (IOException e)
		{
			throw new RuntimeException("Could not save credentials to " + file, e);
		}
	}

	/**
	 * Done before the tokens are written, so they never sit in a file others
	 * can read: a new file is created closed, and one left open by an older
	 * agent is closed before it is overwritten.
	 */
	private static void restrictToOwner(Path file) throws IOException
	{
		if (!file.getFileSystem().supportedFileAttributeViews().contains("posix"))
		{
			return;
		}
		if (Files.exists(file))
		{
			Files.setPosixFilePermissions(file, OWNER_ONLY);
		}
		else
		{
			Files.createFile(file, PosixFilePermissions.asFileAttribute(OWNER_ONLY));
		}
	}

	public void clear()
	{
		Path file = credentialsFile();
		try
		{
			Files.deleteIfExists(file);
		}
		catch (IOException e)
		{
			throw new RuntimeException("Could not clear credentials at " + file, e);
		}
	}
}
