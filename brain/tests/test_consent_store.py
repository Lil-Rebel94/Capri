from capri_brain.consent import State
from capri_brain.consent_store import ConsentStore

def test_consent_request_survives_store_reopen(tmp_path):
    path = str(tmp_path / "consent.sqlite3")
    store = ConsentStore(path)
    created = store.create(
        request_id="r1", action_id="turn-on-tv", target_id="tv",
        capability_id="tv.control", now=100, target_present=True,
    )
    assert created.state is State.AWAITING_FINGERPRINT
    store.answer("r1", __import__("capri_brain.consent", fromlist=["Reply"]).Reply.YES, now=101)
    reopened = ConsentStore(path)
    saved = reopened.get("r1")
    assert saved is not None
    assert saved.verbal_yes is True
    assert saved.state is State.AWAITING_FINGERPRINT

def test_duplicate_consent_id_is_rejected(tmp_path):
    store = ConsentStore(str(tmp_path / "consent.sqlite3"))
    args = dict(request_id="r1", action_id="a", target_id="t",
                capability_id="c", now=1, target_present=True)
    store.create(**args)
    try:
        store.create(**args)
    except ValueError:
        pass
    else:
        raise AssertionError("duplicate consent ID accepted")
