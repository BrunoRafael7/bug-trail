"""Library rules, kept apart from HTTP so they can be tested on their own.

Everything lives in memory. The store has its own calendar, so due dates and
fines can be exercised without waiting for real days to pass.
"""

from dataclasses import asdict, dataclass, field
from datetime import date, timedelta

START_DATE = date(2030, 1, 1)
MAX_ACTIVE_LOANS = 3
LOAN_DAYS = 14
FINE_CENTS_PER_DAY = 100
MAX_FINE_CENTS = 2000


class NotFound(Exception):
    def __init__(self, what: str):
        super().__init__(f"{what} not found")
        self.code = f"{what.upper()}_NOT_FOUND"


class RuleViolation(Exception):
    def __init__(self, code: str, message: str):
        super().__init__(message)
        self.code = code


@dataclass
class Book:
    id: int
    isbn: str
    title: str
    copies: int


@dataclass
class Student:
    id: int
    registration: str
    name: str
    fine_cents: int = 0


@dataclass
class Loan:
    id: int
    book_id: int
    student_id: int
    due_date: date
    renewed: bool = False
    returned: bool = False


@dataclass
class Library:
    today: date = START_DATE
    books: dict[int, Book] = field(default_factory=dict)
    students: dict[int, Student] = field(default_factory=dict)
    loans: dict[int, Loan] = field(default_factory=dict)
    _next_id: int = 1

    def _new_id(self) -> int:
        value = self._next_id
        self._next_id += 1
        return value

    @staticmethod
    def _get(table: dict, key: int, what: str):
        if key not in table:
            raise NotFound(what)
        return table[key]

    def book(self, book_id: int) -> Book:
        return self._get(self.books, book_id, "book")

    def student(self, student_id: int) -> Student:
        return self._get(self.students, student_id, "student")

    def loan(self, loan_id: int) -> Loan:
        return self._get(self.loans, loan_id, "loan")

    def active_loans(self, **filters) -> list[Loan]:
        return [
            loan
            for loan in self.loans.values()
            if not loan.returned
            and all(getattr(loan, name) == value for name, value in filters.items())
        ]

    def describe_book(self, book: Book) -> dict:
        lent = len(self.active_loans(book_id=book.id))
        return {**asdict(book), "available": book.copies - lent}

    def add_book(self, isbn: str, title: str, copies: int) -> Book:
        if any(book.isbn == isbn for book in self.books.values()):  # R1
            raise RuleViolation("ISBN_TAKEN", "A book with this ISBN already exists")
        book = Book(self._new_id(), isbn, title, copies)
        self.books[book.id] = book
        return book

    def delete_book(self, book_id: int) -> None:
        self.book(book_id)
        if self.active_loans(book_id=book_id):  # R10
            raise RuleViolation("BOOK_ON_LOAN", "A book with active loans cannot be deleted")
        del self.books[book_id]

    def add_student(self, registration: str, name: str) -> Student:
        if any(s.registration == registration for s in self.students.values()):  # R2
            raise RuleViolation("REGISTRATION_TAKEN", "This registration already exists")
        student = Student(self._new_id(), registration, name)
        self.students[student.id] = student
        return student

    def lend(self, book_id: int, student_id: int) -> Loan:
        book = self.book(book_id)
        student = self.student(student_id)
        if student.fine_cents > 0:  # R8
            raise RuleViolation("UNPAID_FINE", "The student has an unpaid fine")
        if len(self.active_loans(student_id=student_id)) >= MAX_ACTIVE_LOANS:  # R3
            raise RuleViolation("LOAN_LIMIT", "The student already has 3 active loans")
        if self.active_loans(student_id=student_id, book_id=book_id):  # R5
            raise RuleViolation("ALREADY_BORROWED", "The student already has this book")
        if len(self.active_loans(book_id=book_id)) >= book.copies:  # R4
            raise RuleViolation("NO_COPIES", "All copies of this book are on loan")
        due = self.today + timedelta(days=LOAN_DAYS)  # R6
        loan = Loan(self._new_id(), book_id, student_id, due)
        self.loans[loan.id] = loan
        return loan

    def renew(self, loan_id: int) -> Loan:
        loan = self.loan(loan_id)
        if loan.returned:
            raise RuleViolation("ALREADY_RETURNED", "This loan was already returned")
        if loan.renewed:  # R9
            raise RuleViolation("ALREADY_RENEWED", "A loan can be renewed only once")
        if self.today > loan.due_date:  # R9
            raise RuleViolation("LOAN_OVERDUE", "An overdue loan cannot be renewed")
        loan.due_date += timedelta(days=LOAN_DAYS)
        loan.renewed = True
        return loan

    def give_back(self, loan_id: int) -> tuple[Loan, int]:
        loan = self.loan(loan_id)
        if loan.returned:
            raise RuleViolation("ALREADY_RETURNED", "This loan was already returned")
        days_late = max(0, (self.today - loan.due_date).days)
        fine = min(days_late * FINE_CENTS_PER_DAY, MAX_FINE_CENTS)  # R7
        loan.returned = True
        self.student(loan.student_id).fine_cents += fine
        return loan, fine

    def pay_fine(self, student_id: int) -> Student:
        student = self.student(student_id)
        student.fine_cents = 0
        return student

    def advance(self, days: int) -> date:
        self.today += timedelta(days=days)
        return self.today
