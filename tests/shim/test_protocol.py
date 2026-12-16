"""ARM version-request regressions. Requires pyelftools. Unicorn is optional."""
import struct
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / 'shim'))
import inject

# P0369T, issue #1. Include the first instruction that kills the zero register.
INDIRECT = [
    0xe1a0c00d, 0xe92dd870, 0xe24cb004, 0xe24dd01c, 0xe1a06000, 0xe3a00006, 0xebffb38e,
    0xe3a03000, 0xe3a02001, 0xe59f4100, 0xe08f4004, 0xe2801004, 0xe5c03000, 0xe5c02003,
    0xe1a05000, 0xe5c02001, 0xe5c03002, 0xe5c03004, 0xe5c13001, 0xe5d63004,
]
DIRECT = INDIRECT[:6] + [
    0xebffe138, 0xe3a03000, 0xe3a02001, 0xe3a01003, 0xe59f40fc, 0xe08f4004, 0xe5c03004,
    0xe1a05000, 0xe5c02003, 0xe5c01005, 0xe5c03000, 0xe5c02001, 0xe5c03002, 0xe5d63004,
]


class ProtocolTest(unittest.TestCase):
    def test_direct(self):
        self.assertEqual(inject.version_edits(DIRECT, 7, 6), (3, {9: 0xe3a01007}))

    def test_indirect(self):
        for minor in (0, 7, 255):
            self.assertEqual(inject.version_edits(INDIRECT, minor, 6),
                             (0, {17: 0xe3a03c00 | minor, 18: 0xe1c030b4}))

    def test_shifted_and_different_pointer(self):
        words = [0xe1a00000] + INDIRECT[:]
        words[12] = 0xe2807003  # add r7,r0,#3
        words[19] = 0xe5c73002  # strb r3,[r7,#2]
        self.assertEqual(inject.version_edits(words, 7, 7),
                         (0, {18: 0xe3a03c07, 19: 0xe1c030b4}))

    def test_unsafe(self):
        for i, bad in [(5, 0xe3a00005), (6, 0xea000000), (7, 0xe3a03001), (8, 0xe3a02002),
                       (11, 0xe2801003), (12, 0xe5c03002), (14, 0xe3a01007),
                       (14, 0xebffff00), (18, 0x15c13001), (18, 0xe5e13001),
                       (19, 0xe5d62004), (19, 0xe5d33004)]:
            words = INDIRECT[:]
            words[i] = bad
            with self.subTest(index=i, word=hex(bad)), self.assertRaises(ValueError):
                inject.version_edits(words, 7, 6)
        for words in [DIRECT[:-1] + [0xe5d13004], DIRECT[:-1], INDIRECT[:-1], DIRECT[:15] + DIRECT[14:]]:
            with self.assertRaises(ValueError):
                inject.version_edits(words, 7, 6)

    def test_range(self):
        for bad in (-1, 256):
            with self.assertRaises(SystemExit):
                inject.patch_protocol_version(None, bytearray(), bad)

    def test_arm_execution(self):
        try:
            from unicorn import Uc, UC_ARCH_ARM, UC_MODE_ARM
            from unicorn.arm_const import UC_ARM_REG_R0, UC_ARM_REG_R6, UC_ARM_REG_CPSR
        except ImportError:
            self.skipTest("install unicorn to execute the ARM instructions")

        def execute(words):
            cpu = Uc(UC_ARCH_ARM, UC_MODE_ARM)
            cpu.mem_map(0x1000, 0x1000)
            cpu.mem_write(0x1000, struct.pack('<%dI' % len(words), *words))
            cpu.reg_write(UC_ARM_REG_R0, 0x1800)  # return from new[]
            cpu.reg_write(UC_ARM_REG_R6, 0x1900)
            cpu.mem_write(0x1904, b'\x5a')
            cpu.mem_write(0x17ff, b'\xcc' * 8)
            cpu.emu_start(0x1000 + 7*4, 0x1000 + len(words)*4)
            return cpu.mem_read(0x17ff, 8), [cpu.reg_read(UC_ARM_REG_R0 + i)
                                             for i in range(13)] + [cpu.reg_read(UC_ARM_REG_CPSR)]

        for original in (INDIRECT, DIRECT):
            for minor in (0, 7, 255):
                words = original[:]
                current, edits = inject.version_edits(words, minor, 6)
                for i, value in edits.items():
                    words[i] = value
                before, registers = execute(original)
                after, result = execute(words)
                self.assertEqual(before, b'\xcc\0\1\0\1\0' + bytes([current, 204]))
                self.assertEqual(after, b'\xcc\0\1\0\1\0' + bytes([minor, 204]))
                if original == DIRECT:
                    registers[1] = minor  # existing MOV changes r1 on 04xx
                self.assertEqual(registers, result)


if __name__ == '__main__':
    unittest.main()
