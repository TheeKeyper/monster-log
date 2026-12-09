package com.monsterlog;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.JsonElement;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.util.Filepath;

/**
 * File helpers that protect against half-written or damaged files.
 * Writes go to a temp file and are swapped in atomically, and the previous
 * good version is kept next to the file as ".bak". All file access goes
 * through RuneLite's Filepath, as the Plugin Hub requires.
 */
@Slf4j
final class SafeFiles
{
	private SafeFiles()
	{
	}

	static Filepath backupOf(Filepath target)
	{
		return target.getParent().joinSegment(target.getFileName() + ".bak");
	}

	static void writeAtomically(Gson gson, Filepath target, String content) throws IOException
	{
		target.getParent().createDirectories();

		Filepath tmp = target.getParent().joinSegment(target.getFileName() + ".tmp");
		tmp.write(content);

		// Only keep the old file as the backup if it's actually readable.
		if (target.exists() && isValidJson(gson, target))
		{
			target.copyTo(backupOf(target), StandardCopyOption.REPLACE_EXISTING);
		}

		try
		{
			tmp.moveTo(target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		}
		catch (AtomicMoveNotSupportedException e)
		{
			tmp.moveTo(target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/** Reads the file, falling back to its ".bak" copy if it is missing or damaged. Null if neither works. */
	static <T> T readJson(Gson gson, Filepath target, Class<T> type)
	{
		if (target == null)
		{
			return null;
		}

		for (Filepath path : new Filepath[]{target, backupOf(target)})
		{
			if (!path.exists())
			{
				continue;
			}

			try (Reader reader = path.openBufferedReader())
			{
				T value = gson.fromJson(reader, type);

				if (value != null)
				{
					return value;
				}
			}
			catch (IOException | JsonParseException e)
			{
				log.warn("Monster Log: could not read {}", path, e);
			}
		}

		return null;
	}

	private static boolean isValidJson(Gson gson, Filepath path)
	{
		try (Reader reader = path.openBufferedReader())
		{
			return gson.fromJson(reader, JsonElement.class) != null;
		}
		catch (IOException | JsonParseException e)
		{
			return false;
		}
	}
}
