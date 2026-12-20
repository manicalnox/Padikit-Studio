import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

class Tests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.file = self.root/'Screen.kt'
        self.file.write_text('''object Studio {
 fun draw() { println("ignored()") }
}
private fun screen(
 enabled:Boolean=true
) { Studio.draw() /* ignored() */ }
fun home() { screen() }
fun ignored() {}
''')

    def cli(self,*args):
        return subprocess.check_output([sys.executable,str(Path(__file__).resolve().with_name('cortex.py')),*args],cwd=self.root,text=True)

    def test_callers(self):
        self.assertIn('caller 2 Screen.kt:7 home',self.cli('impact','draw'))
        self.assertNotIn('caller',self.cli('impact','ignored'))
        self.assertIn('screen',self.cli('impact','Studio'))

    def test_cache_and_map(self):
        self.cli('map')
        self.assertIn('0 parsed',self.cli('index'))
        self.file.write_text('fun changed() {}')
        self.assertIn('1 parsed',self.cli('index'))
        self.assertIn('changed',(self.root/'CORTEX_MAP.md').read_text())
        self.file.unlink()
        self.assertIn('0 files',self.cli('index'))

    def test_memory(self):
        self.cli('note','Keep offline','--kind','decision')
        self.assertIn('Keep offline',self.cli('resume'))
        self.assertIn('Keep offline',self.cli('find','offline'))

    def test_duplicates(self):
        (self.root/'one.py').write_text('def first(x): return sorted(set(x))\ndef second(x): return sorted(set(x))')
        self.assertIn('second',self.cli('duplicates'))

    def test_budget(self):
        self.assertLessEqual(len(self.cli('find','screen','--lines','20','--budget','32')),128)

    def test_skip(self):
        (self.root/'build').mkdir()
        (self.root/'build'/'Ignore.java').write_text('class Hidden {}')
        self.assertIn('No matching',self.cli('find','Hidden'))

if __name__=='__main__':
    unittest.main()
