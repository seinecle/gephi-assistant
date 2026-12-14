"""Resolve the independent plugin and server artifacts from their Maven coordinates."""
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]


def coordinates(module):
    pom = ET.parse(module / 'pom.xml')
    return pom.findtext('{*}artifactId') + '-' + pom.findtext('{*}version')


PLUGIN = ROOT / 'modules/GephiAssistant'
SERVER = ROOT / 'server'
NAME = coordinates(PLUGIN)
NBM = PLUGIN / 'target/nbm' / (NAME + '.nbm')
JAR = PLUGIN / 'target' / (NAME + '.jar')
ROUTER = SERVER / 'target' / (coordinates(SERVER) + '.jar')
BUNDLE = ROOT / 'target/deliverables' / (NAME + '.zip')


if __name__ == '__main__':
    import sys
    print({'plugin': JAR, 'nbm': NBM, 'server': ROUTER}[sys.argv[1]])
