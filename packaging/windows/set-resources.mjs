// Gives the start program its icon, name and version.
// node set-resources.mjs <launcher.exe> <output.exe> <icon.ico> <version>
import { readFileSync, writeFileSync } from "node:fs";
import * as ResEdit from "resedit";

const [input, output, icon, version] = process.argv.slice(2);
const exe = ResEdit.NtExecutable.from(readFileSync(input));
const resources = ResEdit.NtExecutableResource.from(exe);

const groups = ResEdit.Resource.IconGroupEntry.fromEntries(resources.entries);
const iconFile = ResEdit.Data.IconFile.from(readFileSync(icon));
ResEdit.Resource.IconGroupEntry.replaceIconsForResource(
  resources.entries,
  groups.length > 0 ? groups[0].id : 1,
  groups.length > 0 ? groups[0].lang : 1033,
  iconFile.icons.map((item) => item.data),
);

const [major, minor = 0, micro = 0] = version.split(".").map(Number);
const existing = ResEdit.Resource.VersionInfo.fromEntries(resources.entries);
const info = existing[0] ?? ResEdit.Resource.VersionInfo.createEmpty();
const lang = { lang: 1033, codepage: 1200 };
for (const old of info.getAllLanguagesForStringValues()) info.removeAllStringValues(old);
info.setFileVersion(major, minor, micro, 0, lang.lang);
info.setProductVersion(major, minor, micro, 0, lang.lang);
info.setStringValues(lang, {
  FileDescription: "TXT to PDF Desktop",
  ProductName: "TXT to PDF Desktop",
  FileVersion: version,
  ProductVersion: version,
  InternalName: "TXT-to-PDF-Desktop",
  OriginalFilename: "TXT-to-PDF-Desktop.exe",
  LegalCopyright: "Apache License 2.0",
});
info.outputToResourceEntries(resources.entries);

resources.outputResource(exe);
writeFileSync(output, Buffer.from(exe.generate()));
