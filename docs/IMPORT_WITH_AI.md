# Moving to SerieusTracker with help from an AI

Coming from another tracker? Export your list from that app and let an AI assistant turn it into a SerieusTracker import file. This page has a prompt you can copy for that.

The AI only has to work out which data in your export is the title, the progress and so on. It does not need to look the shows up: the import file can name shows by title, and the app finds them on AniList or Plex when you import.

The import format itself is described in [FILE_FORMAT.md](FILE_FORMAT.md). This page does not repeat it: the prompt tells the AI to read that file, so there is only one place that describes the format.

## How to use it

1. Export your list from your old app (CSV, JSON, XML, whatever it offers).
2. Open an AI assistant that can read web pages and attached files.
3. Copy the prompt below, paste it, and attach your export file.
4. Answer the questions the AI asks about your data. It should not guess.
5. Copy the import file to your phone and use **Settings → Data → Import**.
6. The app lists the names it could not find. Press **Save report** or **Share report** and give the report to the AI in the same conversation, with the prompt under [Fixing what was not found](#fixing-what-was-not-found). Or follow those shows from the search screen.

Import only adds, so it is safe to import a file, check the result, and import a corrected file afterwards.

**Privacy:** your export may contain more than titles, such as your username, ratings or notes. The import file only needs titles and your progress. If you prefer, remove the other columns before you attach the file.

## The prompt

```text
I want to move my watch list from another app to SerieusTracker, an Android app that tracks anime through AniList and other series through Plex. I have attached an export from my old app. Turn it into a SerieusTracker import file.

1. Read the format first. Fetch and read the specification:
   https://raw.githubusercontent.com/martin-lindelow/SerieusTracker/master/docs/FILE_FORMAT.md
   Follow it exactly. If anything in this prompt disagrees with it, the specification wins. Do not write the format from memory. If you cannot fetch the page, tell me and I will paste it.

2. Look at my export and ask before you convert. Work out which data is the show's title, whether it is anime, the seasons and watched episodes, the status (for example dropped) and when I last watched. Show me the mapping you plan to use with a few example rows, and ask me about anything unclear, for example which entries are anime, how seasons are stored, which statuses count as dropped, and what time zone dates are in. Wait for my answers.

3. Convert. Write one entry per show with the title as `name` and no `id`: the app looks each name up on AniList (anime) or Plex (other series) when I import. Keep in mind:
   - Copy titles exactly as they are in my export. Do not translate, shorten or "correct" them. The app matches names exactly (ignoring case and punctuation) against the English, romaji and native titles and synonyms on AniList, and the title on Plex.
   - Only use `id` if my export already contains AniList ids. Never look up or guess an id.
   - Anime: AniList has a separate entry for each season, and those entries only have season 1 in SerieusTracker. If my old app stores an anime as one show with several seasons, make one entry per season, each with its episodes under season 1, and use the title the old app gives that season. If the export has no separate title for a later season, tell me which entries need a title from me.
   - Other series: use the season numbers from my export.
   For a long list, write a short script (Python with only the standard library is fine) and run it, or give it to me with the command to run it. For a short list you can write the file directly.

4. Check and hand over. Check the file against the specification: valid UTF-8 JSON, `source` on every entry, `seen` and `lastWatched` in forms the specification accepts. Give me the file and a short summary: how many shows, how many anime and other series, and anything you were unsure about. Remind me to import it with Settings → Data → Import, and that the app lists the names it could not find afterwards.
```

## Fixing what was not found

After the import, press **Save report** or **Share report** on the import result and give the report to the AI in the same conversation, together with this prompt:

```text
Here is SerieusTracker's import report for the file you made. Its format is described in the "Import report" section of the same FILE_FORMAT.md. For every name under "notFound", look at the candidates: if one of them clearly is the show from my export, use its id, or one of its titles exactly as written. Ask me when you are not sure, and never pick a candidate only because it is the closest. For entries under "skipped", fix them according to the reason. Then give me a new import file with only the corrected entries. Import only adds, so I can import it on top of the first one.
```

## Tips

- If many names are not found, check how the old app writes titles. A year or other addition in the title, such as "Frieren (2023)", is not part of the AniList or Plex title. Ask the AI to remove such additions and import again.
- If your old app uses AniList, its export probably contains AniList ids. Using them as `id` avoids the name lookup and is the most reliable.
- If something goes wrong, nothing is lost: import never removes shows or unmarks episodes.
