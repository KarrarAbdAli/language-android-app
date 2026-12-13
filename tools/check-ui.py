#!/usr/bin/env python3
"""Every interface text the app shows must be in the website's ui/en.json and translated in each
other ui/<lang>.json (shared/src/commonMain/kotlin/data/Interface.kt; the same check as the iOS app's). Lists the ones that are not.

    python3 tools/check-ui.py [path to the website's site/api/v1]

A key is the English the app writes, T("Play the story"). It is found as its own key in en.json,
as the English of a short key ("ls.playStory": "Play the story"; a plural by its "other" form), or,
for a sentence the website's learn.js uses too, as its own key in the translations.
A new text: add it to the website's ui/en.json as its own key (with plural forms if it shows a
count) and its translation to ui/uk.json, then run the website's tools/check.sh.
"""
import glob
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
API = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, '..', 'Languages Website', 'site', 'api', 'v1')
APP = os.path.join(HERE, 'shared', 'src')


def app_keys():
    keys = {}
    for path in sorted(glob.glob(os.path.join(APP, '**', '*.kt'), recursive=True)):
        lines = open(path, encoding='utf8').read().split('\n')
        for i, line in enumerate(lines, 1):
            if line.strip().startswith('//'):
                continue
            for m in re.finditer(r'\bTL?\("((?:[^"\\]|\\.)*)"', line):
                keys.setdefault(m.group(1).replace('\\"', '"'), f'{os.path.relpath(path, HERE)}:{i}')
    # names shown through T(rawValue): the lesson steps and the skills
    lesson_path = os.path.join(APP, 'commonMain', 'kotlin', 'lessons', 'LessonScreen.kt')
    lesson = open(lesson_path, encoding='utf8').read() if os.path.exists(lesson_path) else ''
    enum = re.search(r'enum class LessonStep\b.*?\n}', lesson, re.S)
    for name in re.findall(r'\("([^"]+)"\)', enum.group(0) if enum else ''):
        keys.setdefault(name, 'LessonStep')
    tabs = open(os.path.join(APP, 'commonMain', 'kotlin', 'screens', 'Tabs.kt'), encoding='utf8').read()
    skills = re.search(r'enum class Skill\b[^\n]*\n\s*([^\n]+);', tabs)
    for name in re.findall(r'\("([a-z]+)"\)', skills.group(1) if skills else ''):
        keys.setdefault(name.capitalize(), 'Skill')
    return keys


def main():
    ui = os.path.join(API, 'ui')
    en = json.load(open(os.path.join(ui, 'en.json'), encoding='utf8'))
    short = {}
    for k, v in en.items():
        text = v if isinstance(v, str) else v.get('other')
        if k != text and (text not in short or k < short[text]):
            short[text] = k
    others = {f[:-5]: json.load(open(os.path.join(ui, f), encoding='utf8'))
              for f in sorted(os.listdir(ui)) if f.endswith('.json') and f != 'en.json'}
    problems = []
    keys = app_keys()
    for key, where in keys.items():
        # an English sentence of the website's learn.js has no entry in en.json, only translations
        if key not in en and key not in short and not any(key in texts for texts in others.values()):
            problems.append(f'{where}: "{key}" is not in ui/en.json')
            continue
        for lang, texts in others.items():
            if key not in texts and short.get(key) not in texts:
                problems.append(f'{where}: "{key}" has no translation in ui/{lang}.json')
    if problems:
        print('\n'.join(f'✗ {p}' for p in problems))
        print(f'{len(problems)} interface texts to add')
        sys.exit(1)
    print(f'✓ {len(keys)} interface texts are in ui/en.json and translated in ' + ', '.join(f'ui/{l}.json' for l in others))


main()
