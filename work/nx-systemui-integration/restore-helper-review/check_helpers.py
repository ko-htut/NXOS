"""Offline fake shell/clock checks. No adb or helper main() invocation."""
import importlib.util
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
spec = importlib.util.spec_from_file_location('restore_native', ROOT/'outputs/restore-native-status-icons.py')
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
checks = []


class Fake:
    def __init__(self, release=3, no_journal=False, feature='1'):
        self.t = 0; self.release = release; self.no_journal = no_journal
        self.feature = feature; self.writes = []; self.serial = 'TLF2608A000083'
        self.build = 'CP3A.260905.010'; self.user = '0'; self.unknown_owned = False

    def now(self): return self.t
    def sleep(self, n): self.t += n

    def shell(self, *args):
        if args[0] == 'getprop': return self.serial if args[1] == 'ro.serialno' else self.build
        if args[:2] == ('am', 'get-current-user'): return self.user
        if args[:4] == ('settings', '--user', '0', 'put'):
            self.writes.append(args); self.feature = args[-1]; return ''
        if args[:4] != ('settings', '--user', '0', 'get'): raise AssertionError(args)
        key = args[-1]
        released = self.no_journal or self.t >= self.release
        if key == 'nx_combined_status_enabled': return self.feature
        if key == 'nx_status_tuner_original': return 'null' if released else '@NX:null'
        if key == 'nx_status_tuner_owned': return 'null' if released else 'camera' if self.unknown_owned else 'wifi,mobile,stacked_mobile'
        if key == 'icon_blacklist': return 'null' if released else 'rotate,headset,wifi,mobile,stacked_mobile'
        raise AssertionError(key)


def rejects(name, action):
    try: action()
    except RuntimeError: checks.append(name); return
    raise AssertionError('Accepted invalid case: '+name)


f = Fake(); m.verify_target(f.shell); checks.append('exact_serial_build_user0_accepted')
for field,value in [('serial','OTHER'),('build','OTHER'),('user','10')]:
    f = Fake(); setattr(f,field,value)
    rejects('wrong_'+field+'_rejected_before_write', lambda f=f: m.verify_target(f.shell))
    assert not f.writes
f = Fake(); m.disable_combined(f.shell, f.now, f.sleep)
assert f.t >= 3 and len(f.writes)==1 and f.writes[0][-2:] == ('nx_combined_status_enabled','0')
checks.append('waits_for_async_journal_and_native_release')
checks.append('only_feature_flag_written_no_journal_or_blacklist_mutation')
f = Fake(release=100)
rejects('unreleased_journal_times_out_before_followup', lambda: m.disable_combined(f.shell,f.now,f.sleep))
assert f.t >25
f = Fake(); f.unknown_owned=True
rejects('unknown_owned_slot_stops_before_mutation', lambda: m.disable_combined(f.shell,f.now,f.sleep))
assert not f.writes
for feature in ('1','0'):
    f = Fake(no_journal=True,feature=feature); m.disable_combined(f.shell,f.now,f.sleep)
    assert f.t >= 10.5
    checks.append('no_journal_worker_grace_with_prior_feature_'+feature)
report={'checks_passed':len(checks),'checks':checks,'fake_transport_only':True,'adb_called':False,'device_operations':False}
Path(__file__).with_name('result.json').write_text(json.dumps(report,indent=2)+'\n')
print(json.dumps(report,indent=2))
