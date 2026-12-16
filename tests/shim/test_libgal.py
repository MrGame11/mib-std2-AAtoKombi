"""Check an original libgal in memory. Pass one or more paths on the command line."""
from contextlib import redirect_stdout
import io
from pathlib import Path
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'shim'))
import inject
from elftools.elf.elffile import ELFFile


class GalTest(unittest.TestCase):
    path = Path(__file__).resolve().parents[2] / 'shim/lib/libext.google.gal.receiver.so'

    def setUp(self):
        if not self.path.is_file():
            self.skipTest("local stock libgal required")
        self.raw = bytearray(self.path.read_bytes())
        self.elf = ELFFile(io.BytesIO(self.raw))

    def test_request_and_hooks(self):
        inject.extra_phdr_offset(self.elf, self.raw)
        refs, init, shutdown = inject.resolve_galrefs(self.elf, self.raw, 6)
        self.assertTrue(all(refs) and all(init) and all(shutdown))
        original = self.raw[:]
        with redirect_stdout(io.StringIO()):
            inject.patch_protocol_version(self.elf, self.raw, 7)
        symbol = self.elf.get_section_by_name('.dynsym').get_symbol_by_name(inject.SYM_SENDVERSION)[0]
        offset = inject.vaddr_to_foff(self.elf)(symbol['st_value'])
        end = offset + symbol['st_size']
        self.assertEqual(original[:offset], self.raw[:offset])
        self.assertEqual(original[end:], self.raw[end:])
        self.assertLessEqual(sum(original[i:i+4] != self.raw[i:i+4] for i in range(offset, end, 4)), 2)

    def test_unknown_vtable(self):
        damaged = self.raw.replace(b'12routeMessageEht', b'12routeChangedEht')
        with self.assertRaisesRegex(SystemExit, 'routeMessage'):
            inject.check_endpoint_tables(ELFFile(io.BytesIO(damaged)))

    def test_overlapping_section(self):
        damaged = self.raw.replace(b'.note.gnu.build-id', b'.note.gnu.occupied')
        with self.assertRaisesRegex(SystemExit, 'overwrite'):
            inject.extra_phdr_offset(ELFFile(io.BytesIO(damaged)), damaged)

    def test_unknown_allocation_leaves_input_unchanged(self):
        symbol = self.elf.get_section_by_name('.dynsym').get_symbol_by_name(inject.SYM_SENDVERSION)[0]
        offset = inject.vaddr_to_foff(self.elf)(symbol['st_value'])
        for i in range(offset, offset + symbol['st_size'], 4):
            if inject.g32(self.raw, i) == 0xe3a00006:
                inject.s32(self.raw, i, 0xe3a00005)
        original = self.raw[:]
        with self.assertRaisesRegex(SystemExit, 'allocation'):
            inject.patch_protocol_version(self.elf, self.raw, 7)
        self.assertEqual(self.raw, original)


if __name__ == '__main__':
    for argument in sys.argv[1:] or [GalTest.path]:
        GalTest.path = Path(argument)
        if not GalTest.path.is_file():
            sys.exit("Missing libgal: " + str(GalTest.path))
        print('Checking', GalTest.path, flush=True)
        if not unittest.main(argv=[sys.argv[0]], exit=False).result.wasSuccessful():
            sys.exit(1)
