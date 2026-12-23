from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

PROJECT = Path(__file__).resolve().parents[1] / 'project'
ANDROID = '{http://schemas.android.com/apk/res/android}'


class AppPackagingTests(unittest.TestCase):
    def test_application_id(self):
        manifest = ET.parse(PROJECT / 'AndroidManifest.xml').getroot()
        self.assertEqual(manifest.get('package'), 'com.fitlog.n0moretosay')

    def test_no_network_or_app_install_permissions(self):
        manifest = ET.parse(PROJECT / 'AndroidManifest.xml').getroot()
        permissions = {p.get(ANDROID + 'name') for p in manifest.findall('uses-permission')}
        for permission in ('INTERNET', 'ACCESS_NETWORK_STATE', 'REQUEST_INSTALL_PACKAGES'):
            self.assertNotIn('android.permission.' + permission, permissions)

    def test_no_automatic_data_backup(self):
        app = ET.parse(PROJECT / 'AndroidManifest.xml').getroot().find('application')
        self.assertEqual(app.get(ANDROID + 'allowBackup'), 'false')
        self.assertEqual(app.get(ANDROID + 'fullBackupContent'), 'false')
        self.assertEqual(app.get(ANDROID + 'dataExtractionRules'), '@xml/backup_rules')
        rules = ET.parse(PROJECT / 'res/xml/backup_rules.xml').getroot()
        for section in ('cloud-backup', 'device-transfer'):
            for domain in ('root', 'file', 'database', 'sharedpref', 'external', 'device_root',
                           'device_file', 'device_database', 'device_sharedpref'):
                self.assertIsNotNone(rules.find(f'{section}/exclude[@domain="{domain}"][@path="."]'))

    def test_no_online_modules_or_payment_asset(self):
        banned = {'Cloud.java', 'CloudRoutes.java', 'AppUpdater.java', 'CommunityWebPage.java',
                  'donate.png', 'network_security_config.xml'}
        self.assertFalse(banned & {p.name for p in PROJECT.rglob('*')})
        for p in PROJECT.rglob('*.java'):
            with self.subTest(source=p.name):
                self.assertNotRegex(p.read_text(encoding='utf-8'),
                                    r'https?://|android\.webkit|java\.net\.|\bCloud\s*\.')
