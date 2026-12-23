from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1] / 'project'


class LocalSourceTests(unittest.TestCase):
    def test_only_local_application_code(self):
        for path in ROOT.rglob('*.java'):
            with self.subTest(file=path.name):
                self.assertNotRegex(path.read_text(), r'(?i)https?://|java\.net\.|android\.webkit|\bnetwork\b|cloud|upload|ACTION_SEND|ACTION_VIEW|联网|服务器|上传')

    def test_app_label(self):
        self.assertIn('name="app_name">FitLog</string>', (ROOT / 'res/values/strings.xml').read_text())
