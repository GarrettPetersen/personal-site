import io
import json
import tempfile
import unittest
from datetime import datetime, timezone
from pathlib import Path
from import_steam import aggregate, refresh

HEADER = """sep=,
Steam Sales data for Private: 2026-11-18 - 2026-11-18

Date,Product(ID#),Product Name,Game,Type,Gross Steam Sales (USD),Chargeback/Returns (USD),VAT/Tax (USD),Net Steam Sales (USD),Country
"""
ROW = '2026-11-18,1575433,Marque &amp; Reprisal,Marque & Reprisal,Steam,10.1234,2.0000,-1.0000,7.1234,"Private, place"\n'
CUTOFF = datetime(2026, 11, 20, tzinfo=timezone.utc)


class SteamTest(unittest.TestCase):
    def test_isolation_precision_and_duplicates(self):
        data = HEADER + ROW * 2 + ROW.replace('1575433', '777') + ROW.replace('Steam', 'Retail')
        report = aggregate(io.StringIO(data), CUTOFF)
        self.assertEqual(report['days'], [dict(date='2026-11-18', gross=101234, returns=20000, tax=-10000, store=71234)])
        self.assertNotIn('Private', json.dumps(report))

    def test_revisions_replace_and_fail_closed(self):
        with tempfile.TemporaryDirectory() as folder:
            csv = Path(folder) / 'private.csv'
            output = Path(folder) / 'result.json'
            csv.write_text(HEADER + ROW)
            refresh(csv, CUTOFF, output)
            csv.write_text(HEADER + ROW.replace('2.0000', '12.0000').replace('7.1234', '-2.8766'))
            newer = CUTOFF.replace(day=21)
            refresh(csv, newer, output)
            refresh(csv, newer, output)
            self.assertEqual(json.loads(output.read_text())['days'][0]['store'], -28766)
            with self.assertRaises(ValueError):
                refresh(csv, CUTOFF, output)

    def test_invalid_reports(self):
        for data in (HEADER, HEADER + ROW.replace('7.1234', '7.1235'),
                     HEADER.replace('VAT/Tax (USD)', 'VAT/Tax (EUR)') + ROW,
                     HEADER.replace(' - 2026-11-18', ' - 2026-11-19') + ROW,
                     HEADER + ROW.replace('10.1234', ''), HEADER + ROW.replace('Reprisal', 'Other')):
            with self.assertRaises(ValueError):
                aggregate(io.StringIO(data), CUTOFF)
        with self.assertRaises(ValueError):
            aggregate(io.StringIO(HEADER + ROW), CUTOFF.replace(day=19, hour=2))
