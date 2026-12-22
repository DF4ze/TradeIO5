import unittest

from tools.research import rainbow_bull_confirmation as confirm


class BullConfirmationTest(unittest.TestCase):
    def timeline(self, raw, rule):
        rows=[(str(i),r,100+i,1,100,.5,.1) for i,r in enumerate(raw)]
        return [r[1] for r in confirm.confirm(rows,rule,10)]

    def test_short_rebound_does_not_change_rainbow_set(self):
        self.assertEqual(self.timeline([1,-1,1,1,-1,1,1,1,-1],"Bull3"),
                         [1,-1,-1,-1,-1,-1,-1,1,-1])

    def test_bear_transition_remains_immediate(self):
        self.assertEqual(self.timeline([-1,1,1,-1],"Bull2"),[-1,-1,1,-1])

    def test_future_candles_cannot_change_existing_confirmation(self):
        raw=[1,-1,-1,1,1,1,-1,1,1,1,1,-1,1,1,1,1,1,1]
        for rule in confirm.RULES:
            full=self.timeline(raw,rule)
            for i in range(1,len(raw)):
                self.assertEqual(self.timeline(raw[:i],rule),full[:i])
