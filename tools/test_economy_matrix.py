import json
import tempfile
import unittest
from itertools import product
from pathlib import Path

from economy_checks import matrix_coverage


class MatrixTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        (self.root / "settings.csv").write_text("key\nz\na\n", encoding="utf-8")
        self.data = dict(version=1,
                         axes=[dict(key=k, valid=[0, 1], malformed="bad", accepted=1,
                                    rejected=0, normalized=0) for k in ("a", "z")],
                         rows=["".join(pair) for pair in product("01x", repeat=2)])

    def audit(self):
        (self.root / "matrix.json").write_text(json.dumps(self.data), encoding="utf-8")
        return matrix_coverage(self.root)

    def test_pairs_recounted_from_completed_rows(self):
        self.data["pairs"] = 999
        self.assertEqual(dict(keys=2, alternateKeys=2, noAlternative=[], probes=4,
                              rows=9, pairs=9, validPairs=4), self.audit())

    def test_missing_one_pair_is_caught_even_when_both_values_remain(self):
        self.data["rows"].remove("1x")
        with self.assertRaisesRegex(ValueError, "uncovered matrix pair a=1, z=x"):
            self.audit()

    def test_stale_inventory_duplicate_and_unsupported_version(self):
        for keys in (["a", "a"], ["a", "x"], ["z", "a"]):
            with self.subTest(keys=keys), self.assertRaisesRegex(ValueError, "inventory"):
                for axis, name in zip(self.data["axes"], keys):
                    axis["key"] = name
                self.audit()
        for version in (None, True, "1", 2):
            self.data["version"] = version
            with self.assertRaisesRegex(ValueError, "version"):
                self.audit()

    def test_bad_codes_shape_and_duplicate_rows_fail(self):
        for first in (None, "00x", "0", "x0", "0?", "20"):
            self.data["rows"][0] = first
            with self.subTest(first=first), self.assertRaises(ValueError):
                self.audit()

    def test_choices_must_be_distinct_and_backed_by_probes(self):
        self.data["axes"][0]["valid"] = [0, 0]
        with self.assertRaisesRegex(ValueError, "duplicate"):
            self.audit()
        self.data["axes"][0]["valid"] = [0, 1, 2]
        with self.assertRaisesRegex(ValueError, "probe counts"):
            self.audit()

    def test_new_field_with_no_known_alternative_is_explicit(self):
        self.data["axes"][1].update(valid=[0], accepted=0, rejected=1)
        self.data["rows"] = [row for row in self.data["rows"] if row[1] != "1"]
        report = self.audit()
        self.assertEqual(["z"], report["noAlternative"])
        self.assertEqual(6, report["pairs"])


if __name__ == "__main__":
    unittest.main()
