import json
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from library_api.app import DEMO_KEY, create_app
from library_api.store import Library

EXAMPLES = Path(__file__).resolve().parents[2] / "server/src/main/resources/examples"


@pytest.fixture
def api():
    return TestClient(create_app(), headers={"X-Api-Key": DEMO_KEY})


def add_book(api, number, copies=1):
    body = {"isbn": f"isbn-{number}", "title": f"Example Book {number}", "copies": copies}
    return api.post("/books", json=body)


def add_student(api, number):
    body = {"registration": f"demo-{number}", "name": f"Example Student {number}"}
    return api.post("/students", json=body)


def lend(api, book, student):
    return api.post("/loans", json={"book_id": book, "student_id": student})


def refused(response, code):
    assert response.status_code == 409
    assert response.json()["code"] == code


def test_isbn_and_registration_are_unique(api):
    assert add_book(api, 1).status_code == 201
    refused(add_book(api, 1), "ISBN_TAKEN")
    assert add_student(api, 1).status_code == 201
    refused(add_student(api, 1), "REGISTRATION_TAKEN")


def test_three_loans_are_allowed_and_the_fourth_is_refused(api):
    books = [add_book(api, n).json()["id"] for n in range(4)]
    student = add_student(api, 1).json()["id"]
    loans = [lend(api, book, student) for book in books[:3]]
    assert [loan.status_code for loan in loans] == [201, 201, 201]
    refused(lend(api, books[3], student), "LOAN_LIMIT")
    api.post(f"/loans/{loans[0].json()['id']}/return")
    assert lend(api, books[3], student).status_code == 201


def test_copies_and_repeated_loans(api):
    book = add_book(api, 1, copies=2).json()["id"]
    students = [add_student(api, n).json()["id"] for n in range(3)]
    assert lend(api, book, students[0]).status_code == 201
    refused(lend(api, book, students[0]), "ALREADY_BORROWED")
    assert lend(api, book, students[1]).status_code == 201
    refused(lend(api, book, students[2]), "NO_COPIES")


@pytest.mark.parametrize("days, fine", [(14, 0), (15, 100), (34, 2000), (35, 2000)])
def test_fine_by_return_day(api, days, fine):
    book, student = add_book(api, 1).json()["id"], add_student(api, 1).json()["id"]
    loan = lend(api, book, student).json()
    assert loan["due_date"] == "2030-01-15"
    api.post("/demo/clock", json={"days": days})
    assert api.post(f"/loans/{loan['id']}/return").json()["fine_charged_cents"] == fine
    if fine:
        refused(lend(api, book, student), "UNPAID_FINE")
        api.post(f"/students/{student}/fine/payment")
    assert lend(api, book, student).status_code == 201


def test_renewal(api):
    books = [add_book(api, n).json()["id"] for n in range(2)]
    student = add_student(api, 1).json()["id"]
    first, second = (lend(api, book, student).json()["id"] for book in books)
    api.post("/demo/clock", json={"days": 14})
    assert api.post(f"/loans/{first}/renewal").json()["due_date"] == "2030-01-29"
    refused(api.post(f"/loans/{first}/renewal"), "ALREADY_RENEWED")
    api.post("/demo/clock", json={"days": 1})
    refused(api.post(f"/loans/{second}/renewal"), "LOAN_OVERDUE")


def test_book_on_loan_cannot_be_deleted(api):
    book, student = add_book(api, 1).json()["id"], add_student(api, 1).json()["id"]
    loan = lend(api, book, student).json()["id"]
    refused(api.delete(f"/books/{book}"), "BOOK_ON_LOAN")
    api.post(f"/loans/{loan}/return")
    assert api.delete(f"/books/{book}").status_code == 204
    assert api.get(f"/books/{book}").json()["code"] == "BOOK_NOT_FOUND"


def test_writes_need_the_key(api):
    assert api.post("/loans", json={}, headers={"X-Api-Key": "wrong"}).status_code == 401


def test_openapi_file_of_the_example_is_current():
    document = json.loads((EXAMPLES / "library-openapi.json").read_text(encoding="utf-8"))
    current = json.loads(json.dumps(create_app().openapi()))

    # Compare the operations only; framework wording may change between versions.
    def operations(spec):
        return {
            (path, method): sorted(details["responses"])
            for path, item in spec["paths"].items()
            for method, details in item.items()
        }

    assert operations(document) == operations(current)


def replay_example_bug(api):
    """Run the bug shown by BugTrail's example. Return its last step and the answer."""
    [bug] = json.loads((EXAMPLES / "library-result.json").read_text(encoding="utf-8"))["bugs"]
    for step in [*bug["setup"], *bug["path"]]:
        answer = api.request(step["method"], step["path"], json=step["body"])
        if step is not bug["path"][-1]:
            assert answer.status_code == step["received"]["status"]
    return step, answer


def test_example_bug_is_possible(api, monkeypatch):
    last, answer = replay_example_bug(api)
    assert answer.status_code == last["expected"]["status"]  # this API is correct

    correct = Library.active_loans

    def counts_returned_books(self, **filters):
        if set(filters) == {"student_id"}:
            return [loan for loan in self.loans.values() if loan.student_id == filters["student_id"]]
        return correct(self, **filters)

    monkeypatch.setattr(Library, "active_loans", counts_returned_books)
    api.post("/demo/reset")
    last, answer = replay_example_bug(api)
    assert (answer.status_code, answer.json()["code"]) == (
        last["received"]["status"], last["received"]["code"])
