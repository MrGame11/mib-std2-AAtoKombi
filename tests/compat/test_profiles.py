"""Reproduce API differences with a private copy of a standard HMI JAR. Requires JDK 8."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
FIRMWARE = Path(os.environ.get('MIBHMI', ROOT / 'jar/lib/MIBHMI.jar')).resolve()


def reduced_jar(dest, broken_factory=False):
    # Rename constant-pool strings without changing their length. Never run these classes.
    removed = ('/ASLAndroidAutoExBoxServiceImpl.class', '/ExboxGuidanceListenerImpl.class')
    methods = {
        'ConfigurationManagerGenerated.class': b'getSystemKeyPanelInstance',
        'MediaService.class': b'getCurrentlyPlayedFolderName',
        'CurrentStationInfoStage.class': b'getDabRadioListState',
    }
    if broken_factory:
        methods['AudioSDBindingFactoryAll.class'] = b'createNewCurrentStationInfoStage'
    with ZipFile(FIRMWARE) as src, ZipFile(dest, 'w') as out:
        for name in src.namelist():
            if name.endswith(removed):
                continue
            data = src.read(name)
            method = methods.get(name.split('/')[-1])
            if method:
                data = data.replace(method, b'X' + method[1:])
            out.writestr(name, data)


@unittest.skipUnless(FIRMWARE.is_file(), "local standard MIBHMI.jar required")
class ProfileTest(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        for directory in ('jar/src', 'jar/compat', 'tests/compat', 'tests/host'):
            shutil.copytree(ROOT / directory, self.root / directory)
        shutil.copyfile(ROOT / 'jar/build.sh', self.root / 'jar/build.sh')
        self.jar = self.root / 'firmware.jar'

    def run_script(self, script, success=True, profile='auto'):
        result = subprocess.run(['sh', script], cwd=self.root, stdout=subprocess.PIPE,
                                stderr=subprocess.STDOUT, universal_newlines=True,
                                env=dict(os.environ, MIBHMI=str(self.jar), HMI_PROFILE=profile))
        self.assertEqual(result.returncode == 0, success, result.stdout)
        if not success:
            for file in ('AAtoKombi.jar', 'profile'):
                self.assertFalse((self.root / 'jar/build' / file).exists())
        return result.stdout

    def test_api_differences(self):
        reduced_jar(self.jar)
        self.assertIn('HMI profile: legacy', self.run_script('jar/build.sh'))
        self.run_script('tests/compat/run.sh')
        self.run_script('jar/build.sh', success=False, profile='standard')

    def test_unknown_binding(self):
        reduced_jar(self.jar, broken_factory=True)
        self.assertIn('Unsupported HMI factory',
                      self.run_script('jar/build.sh', success=False, profile='legacy'))

    def test_unrelated_error(self):
        reduced_jar(self.jar)
        (self.root / 'jar/src/Broken.java').write_text('class Broken { MissingType value; }')
        output = self.run_script('jar/build.sh', success=False)
        self.assertIn('Broken.java', output)
        self.assertNotIn('EXPERIMENTAL', output)


if __name__ == '__main__':
    unittest.main()
