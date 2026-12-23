import os
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class CatalogTests(unittest.TestCase):
    @unittest.skipUnless(os.getenv('FITLOG_ANDROID_JSON_JAR'), 'Set FITLOG_ANDROID_JSON_JAR')
    def test_catalog_parser_on_jvm(self):
        jar = str(Path(os.environ['FITLOG_ANDROID_JSON_JAR']).resolve())
        jdk = Path(os.environ['JAVA_HOME']) / 'bin' if 'JAVA_HOME' in os.environ else Path()
        with tempfile.TemporaryDirectory() as temp:
            subprocess.run([str(jdk / 'javac'), '--release', '8', '-encoding', 'UTF-8', '-cp', jar,
                            '-d', temp, ROOT / 'project/java/com/fitlog/n0moretosay/ExerciseCatalog.java',
                            ROOT / 'tests/ExerciseCatalogRegression.java'], check=True)
            subprocess.run([str(jdk / 'java'), '-cp', os.pathsep.join((temp, jar)),
                            'com.fitlog.n0moretosay.ExerciseCatalogRegression'], check=True)
