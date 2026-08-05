import { execFileSync } from "node:child_process";
import { readdirSync, readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import path from "node:path";

const languageDirectory = fileURLToPath(
    new URL("../../src/main/resources/data/heos/lang/", import.meta.url)
);
const sourceLanguageName = "en_us";

function git(args) {
    return execFileSync("git", args, { encoding: "utf8" });
}

function changedAtByKey(file) {
    const timestamps = new Map();
    const blame = git(["blame", "--line-porcelain", "--", file]).split("\n");
    let timestamp = 0;

    for (const entry of blame) {
        if (entry.startsWith("author-time ")) {
            timestamp = Number(entry.slice("author-time ".length));
            continue;
        }
        if (!entry.startsWith("\t")) continue;

        const match = entry.slice(1).match(/^\s*"((?:\\.|[^"\\])*)"\s*:/);
        if (match) timestamps.set(JSON.parse(`"${match[1]}"`), timestamp);
    }
    return timestamps;
}

function readLanguage(fileName) {
    const file = path.join(languageDirectory, fileName);
    const content = readFileSync(file, "utf8");
    const translations = JSON.parse(content);
    if (!translations || Array.isArray(translations) || typeof translations !== "object") {
        throw new Error(`${fileName} must contain a JSON object.`);
    }

    const timestamps = changedAtByKey(file);
    const entries = new Map();
    for (const key of Object.keys(translations)) {
        entries.set(key, timestamps.get(key) ?? 0);
    }
    return { name: path.parse(fileName).name, entries };
}

function compare(source, translation) {
    const missing = [...source.entries.keys()].filter((key) => !translation.entries.has(key));
    const extra = [...translation.entries.keys()].filter((key) => !source.entries.has(key));
    const outdated = [...translation.entries.keys()].filter((key) =>
        source.entries.has(key) && source.entries.get(key) > translation.entries.get(key)
    );
    return { missing, extra, outdated };
}

function formatTime(timestamp) {
    return new Date(timestamp * 1000).toLocaleString("en-GB", {
        timeZone: "UTC",
        dateStyle: "medium",
        timeStyle: "medium",
    });
}

const languages = readdirSync(languageDirectory)
    .filter((file) => file.endsWith(".json"))
    .sort()
    .map(readLanguage);
const source = languages.find((language) => language.name === sourceLanguageName);
if (!source) throw new Error(`Source language "${sourceLanguageName}" was not found.`);

const upToDate = [];
for (const language of languages) {
    if (language === source) continue;
    const { missing, extra, outdated } = compare(source, language);
    if (missing.length + extra.length + outdated.length === 0) {
        upToDate.push(language.name);
        continue;
    }

    console.log(`=== ${language.name} ===`);
    for (const [label, keys] of [["Missing", missing], ["Extra", extra]]) {
        if (!keys.length) continue;
        console.log(`${label} (${keys.length}):`);
        keys.forEach((key) => console.log(`- ${key}`));
        console.log();
    }
    if (outdated.length) {
        console.log(`Outdated (${outdated.length}):`);
        for (const key of outdated) {
            console.log(`- ${key} (updated ${formatTime(language.entries.get(key))}, source updated ${formatTime(source.entries.get(key))})`);
        }
        console.log();
    }
}

if (upToDate.length) console.log(`Up to date: ${upToDate.join(", ")}`);
