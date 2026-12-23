# Language files

Still is built in English only (`app/src/main/res/values/strings.xml`). Every other language
lives here as `languages/<code>/strings.xml`, with the same names and placeholders as English.

`scripts/make-packs.py` checks each one against English and writes `dist/packs/still-lang-<tag>.pack`,
which every release attaches. In the app, Settings, Language adds one from the file picker. A name
missing here stays English on screen.

Rules the app enforces when it reads a file: placeholders match English exactly, a plural form may
leave out the number but never add one, only `%s`, `%d`, `%1$s`, `%1$d` and `%%` are allowed, and the
file is at most 512 KB. To add a language, add a folder here and its name to `NAMES` in the script.
