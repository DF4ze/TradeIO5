import unittest

from tools.research.rainbow_bull_risk import gate


class BullRiskTests(unittest.TestCase):
    def games(self, raw, risk, policy):
        return [r[1] for r in gate(list(zip(range(len(raw)),raw,risk,strict=True)),policy)]

    def test_two_closes_by_default(self):
        self.assertEqual(self.games([-1,1,1,1,-1],[0,.99,.59,1,0],"Risk60x5"),[-1,-1,1,1,-1])

    def test_threshold_uses_the_second_close_and_resets_after_bear(self):
        self.assertEqual(self.games([-1,1,1,1,-1,1,1],[0,.2,.6,0,0,.2,.3],"Risk60x5"),
                         [-1,-1,-1,-1,-1,-1,1])

    def test_early_release_requires_two_calm_closes_after_extension(self):
        self.assertEqual(self.games([-1,1,1,1,1,1,-1],[0,.6,.7,.35,.36,.33,0],"Risk60Release"),
                         [-1,-1,-1,-1,-1,-1,-1])
        self.assertEqual(self.games([-1,1,1,1,1],[0,.6,.7,.35,.31],"Risk60Release"),
                         [-1,-1,-1,-1,1])

    def test_history_is_independent_of_future(self):
        rows=list(zip(range(14),[-1]+[1]*10+[-1,1,1],[0,.91,.94]+[.4]*11,strict=True))
        for rule in ("Risk60Twice","Risk60Release","Risk90x10"):
            result=list(gate(rows,rule))
            for n in range(1,len(rows)):
                self.assertEqual(result[:n],list(gate(rows[:n],rule)))
