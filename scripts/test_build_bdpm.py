"""Tests of parse_units. Run from the repository root: python3 -m unittest discover -s scripts -v

Add a case here for every label of the database that is read wrong."""
import contextlib
import http.client
import io
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import build_bdpm
from build_bdpm import container_kind, parse_units


class ContainerKindTest(unittest.TestCase):
    def check(self, label, expected):
        unit = parse_units(label)[1]
        self.assertEqual(container_kind(label, unit), expected, label)

    def test_creams_and_drops_are_counted_by_container(self):
        self.check("1 flacon(s) polyéthylène de 10 ml", "flacon")  # Multicrom
        self.check("1 tube(s) aluminium verni de 30 g", "tube")  # econazole
        self.check("1 pot(s) de 30 g", "pot")

    def test_the_doses_of_an_inhaler_or_a_spray_are_only_approximate(self):
        self.check("1 flacon(s) pressurisé(s) aluminium avec valve(s) doseuse(s) avec embout(s) buccal(aux) de 200 dose(s)", "flacon")  # Ventoline
        self.check("1 cartouche(s) acrylonitrile butadiène styrène polypropylène de 200 dose(s) avec inhalateur", "cartouche")  # Novolizer
        self.check("1 boîte(s) de 12 dose(s)", "")
        self.check("20 sachet(s)-dose(s) papier aluminium polyéthylène de 1 dose(s)", "")

    def test_what_is_counted_in_units_is_not(self):
        self.check("plaquette(s) PVC PVDC aluminium de 30 comprimé(s)", "")
        self.check("1 flacon(s) polyéthylène de 30 comprimé(s)", "")
        self.check("1 seringue préremplie en verre de 0,5 ml avec aiguille", "")
        self.check("1 ampoule(s) en verre jaune(brun) de 5 ml", "")  # used whole: counted as ampoules
        self.check("20 récipient(s) unidose(s) polyéthylène de 2 ml", "")
        self.check("56 comprimés sous plaquettes de 4 x 14 comprimés (7 comprimés de 45 mg)", "")  # a strength, not a measure
        self.check("6 (3 x 2) stylos préremplis en verre de 0,4 mL (multipack)", "")

    def test_a_measure_is_counted_by_container_even_when_the_label_does_not_name_it(self):
        self.check("1 boîte(s) carton de 350 g", "boîte")
        self.check("1 bouteille acier ou aluminium de 5 l munie d'un robinet", "bouteille")
        self.check("flacon(s) en verre de 2000 UI - flacon(s) en verre de 5 ml avec dispositif de transfert", "flacon")
        self.check("évaporateur fixe acier de 100 l", "contenant")
        self.check("1 récipient(s) multidose(s) avec système de fermeture muni d'un capuchon de 30 g", "récipient")


class ParseUnitsTest(unittest.TestCase):
    def check(self, label, expected):
        self.assertEqual(parse_units(label), expected, label)

    def test_blister(self):
        self.check("plaquette(s) PVC PVDC aluminium de 30 comprimé(s)", (30, "comprimé", True))
        self.check("plaquettes polyamide aluminium PVC-Aluminium de 14 comprimés", (14, "comprimé", True))
        self.check("plaquette(s) PVC aluminium de 100 gélule(s)", (100, "gélule", True))

    def test_leading_multiplier(self):
        self.check("3 pilulier(s) polypropylène de 30 comprimé(s)", (90, "comprimé", True))
        self.check("28 plaquette(s) thermoformée(s) PVC PVDC aluminium de 1 comprimé(s)", (28, "comprimé", True))

    def test_single_volume_or_weight_is_not_reliable(self):
        self.check("1 flacon(s) polyéthylène de 30 ml", (30, "ml", False))
        self.check("flacon(s) en verre brun de 150 ml avec gobelet(s) doseur(s) polypropylène", (150, "ml", False))
        self.check("1 pot(s) polypropylène de 20 g", (20, "g", False))

    def test_what_is_used_whole_is_counted_by_container_even_alone(self):
        self.check("1 stylo prérempli en verre de 1,14 ml", (1, "stylo", True))
        self.check("1 ampoule(s) en verre jaune(brun) de 5 ml", (1, "ampoule", True))
        self.check("1 seringue préremplie en verre de 0,25 mL avec 2 aiguilles", (1, "seringue", True))
        self.check("1 récipient(s) multidose(s) avec système de fermeture muni d'un capuchon de 30 g", (30, "g", False))

    def test_several_containers_of_a_volume_are_counted(self):
        self.check("20 récipient(s) unidose(s) polyéthylène de 0,3 ml", (20, "récipient", True))
        self.check("10 flacon(s) polypropylène de 50 ml", (10, "flacon", True))
        self.check("2 stylos préremplis en verre à usage unique de 1,14 ml", (2, "stylo", True))

    def test_containers_without_content(self):
        self.check("90 sachet(s) polytéréphtalate (PET) polyéthylène basse densité (PEBD) aluminium", (90, "sachet", True))
        self.check("2 boite(s) polypropylène", (2, "boîte", True))
        self.check("1 flacon(s) en verre", (1, "flacon", True))
        self.check("10 sachet(s) polyéthylène de 100 cm2", (10, "sachet", True))

    def test_mixed_content_is_not_reliable(self):
        _, unit, reliable = parse_units("3 plaquette(s) PVC-Aluminium de 24 comprimé(s) jaunes et de 4 comprimé(s) blancs")
        self.assertEqual((unit, reliable), ("comprimé", False))

    def test_nothing_to_read(self):
        self.check("1 boite(s) de 1  pansement(s)", (None, None, False))
        self.check("sachet(s) papier aluminium de 5 emplâtre(s)", (None, None, False))
        self.check("", (None, None, False))


class KeepOnFailureTest(unittest.TestCase):
    def test_a_download_cut_short_keeps_the_existing_database(self):
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            (out / "presentations.tsv").write_text("line\n")
            (out / "version.json").write_text('{"date": "2026-01-01"}')
            cut = mock.patch.object(build_bdpm, "build", side_effect=http.client.IncompleteRead(b""))
            argv = mock.patch.object(sys, "argv", ["build_bdpm.py", "--keep-on-failure"])
            with cut, argv, mock.patch.object(build_bdpm, "OUT", out), contextlib.redirect_stderr(io.StringIO()) as warned:
                build_bdpm.main()
            self.assertIn("keeping the one of 2026-01-01", warned.getvalue())
            self.assertEqual((out / "presentations.tsv").read_text(), "line\n")


if __name__ == "__main__":
    unittest.main()
