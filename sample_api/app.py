"""HTTP layer of the sample library API.

Handlers are ``async`` and never await, so requests run one at a time and the
in-memory store needs no locking.
"""

from datetime import date

from fastapi import Depends, FastAPI, Header, HTTPException, Request
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from .store import Library, NotFound, RuleViolation

# Not a secret: a fixed key for a demo API that only runs on your machine.
DEMO_KEY = "demo-librarian-key"


class ErrorOut(BaseModel):
    code: str
    message: str


class BookIn(BaseModel):
    isbn: str = Field(min_length=1)
    title: str = Field(min_length=1)
    copies: int = Field(ge=1)


class BookOut(BookIn):
    id: int
    available: int


class StudentIn(BaseModel):
    registration: str = Field(min_length=1)
    name: str = Field(min_length=1)


class StudentOut(StudentIn):
    id: int
    fine_cents: int


class LoanIn(BaseModel):
    book_id: int
    student_id: int


class LoanOut(LoanIn):
    id: int
    due_date: date
    renewed: bool
    returned: bool


class ReturnOut(LoanOut):
    fine_charged_cents: int


class ClockIn(BaseModel):
    days: int = Field(ge=1, le=365)


class ClockOut(BaseModel):
    today: date


def errors(*codes: int) -> dict:
    return {code: {"model": ErrorOut} for code in codes}


async def require_key(x_api_key: str | None = Header(default=None)) -> None:
    if x_api_key != DEMO_KEY:
        raise HTTPException(401, "Missing or invalid X-Api-Key header")


def create_app() -> FastAPI:
    app = FastAPI(title="Sample Library API", version="1.0.0")
    app.state.library = Library()
    secured = [Depends(require_key)]

    def library() -> Library:
        return app.state.library

    @app.exception_handler(NotFound)
    async def not_found(_: Request, exc: NotFound):
        return JSONResponse({"code": exc.code, "message": str(exc)}, 404)

    @app.exception_handler(RuleViolation)
    async def rule_violation(_: Request, exc: RuleViolation):
        return JSONResponse({"code": exc.code, "message": str(exc)}, 409)

    @app.exception_handler(HTTPException)
    async def http_error(_: Request, exc: HTTPException):
        code = "UNAUTHORIZED" if exc.status_code == 401 else "HTTP_ERROR"
        return JSONResponse({"code": code, "message": exc.detail}, exc.status_code)

    @app.get("/books", response_model=list[BookOut])
    async def list_books():
        return [library().describe_book(book) for book in library().books.values()]

    @app.post("/books", status_code=201, response_model=BookOut,
              responses=errors(401, 409), dependencies=secured)
    async def add_book(body: BookIn):
        return library().describe_book(library().add_book(**body.model_dump()))

    @app.get("/books/{book_id}", response_model=BookOut, responses=errors(404))
    async def get_book(book_id: int):
        return library().describe_book(library().book(book_id))

    @app.delete("/books/{book_id}", status_code=204,
                responses=errors(401, 404, 409), dependencies=secured)
    async def delete_book(book_id: int):
        library().delete_book(book_id)

    @app.post("/students", status_code=201, response_model=StudentOut,
              responses=errors(401, 409), dependencies=secured)
    async def add_student(body: StudentIn):
        return vars(library().add_student(**body.model_dump()))

    @app.get("/students/{student_id}", response_model=StudentOut, responses=errors(404))
    async def get_student(student_id: int):
        return vars(library().student(student_id))

    @app.post("/students/{student_id}/fine/payment", response_model=StudentOut,
              responses=errors(401, 404), dependencies=secured)
    async def pay_fine(student_id: int):
        return vars(library().pay_fine(student_id))

    @app.post("/loans", status_code=201, response_model=LoanOut,
              responses=errors(401, 404, 409), dependencies=secured)
    async def lend(body: LoanIn):
        return vars(library().lend(**body.model_dump()))

    @app.post("/loans/{loan_id}/renewal", response_model=LoanOut,
              responses=errors(401, 404, 409), dependencies=secured)
    async def renew(loan_id: int):
        return vars(library().renew(loan_id))

    @app.post("/loans/{loan_id}/return", response_model=ReturnOut,
              responses=errors(401, 404, 409), dependencies=secured)
    async def give_back(loan_id: int):
        loan, fine = library().give_back(loan_id)
        return {**vars(loan), "fine_charged_cents": fine}

    @app.post("/demo/clock", response_model=ClockOut,
              responses=errors(401), dependencies=secured)
    async def advance_clock(body: ClockIn):
        return {"today": library().advance(body.days)}

    @app.post("/demo/reset", status_code=204,
              responses=errors(401), dependencies=secured)
    async def reset():
        app.state.library = Library()

    return app


app = create_app()
