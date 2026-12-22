import unittest

from tools.research import rainbow_bands as b


class TestBands(unittest.TestCase):
    def test_strong_support_and_pressure(self):
        for normal in (1.25, 1.75):
            for rule in ("Smooth","Guard","Wide","Dual","Fast","Wick","Shock"):
                lo, mid, hi = [b.width(rule,normal,x,1-x,x,True) for x in (0,.5,1)]
                self.assertLessEqual(.5,lo)
                self.assertLessEqual(lo,mid)
                self.assertLessEqual(mid,hi)
                self.assertLessEqual(hi,2.25)

    def test_protect_wick(self):
        self.assertEqual(1.75,b.width("Guard",1.75,.05,.97,0,False))
        self.assertLess(b.width("Guard",1.75,.05,.97,0,True),1)
        self.assertEqual(2,b.width("Wick",1.75,.05,.97,0,False))

    def test_controls(self):
        self.assertEqual(1.25,b.width("Fix125",1.75,.03,.75,.9,True))
        self.assertEqual(.5,b.width("RiskOnly",1.75,.03,1,.9,True))
        self.assertEqual(1.75,b.width("ForceOnly",1.75,.03,1,1,True))

    def test_prefix_independent_of_future(self):
        def row(i):
            return dict(date=f"2021-01-{i:02}",means={30:100,50:100,100:100},
                        close=103 if i<9 else 98,low=102 if i<9 else 96,atr=1,
                        regression=0,support={(1,50):(.1,.8),(-1,30):(.8,.1)},
                        dailyStrength={(1,50):.1,(-1,30):.8})
        rows = [row(i) for i in range(1,15)]
        for rule in b.ADAPT+b.CONTROLS+b.CONSTANT:
            signals = list(b.replay(rows,"ETH",rule))
            self.assertEqual(signals[:10],list(b.replay(rows[:10],"ETH",rule)))
            self.assertEqual([s[3] for s in signals],[1]*8+[-1]*6)
