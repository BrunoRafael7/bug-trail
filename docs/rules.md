# Rules of the sample library API

The library, its books and its students are invented.

| Rule | Description | Error code |
|---|---|---|
| R1 | Two books cannot have the same ISBN. | `ISBN_TAKEN` |
| R2 | Two students cannot have the same registration. | `REGISTRATION_TAKEN` |
| R3 | A student can have at most 3 active loans. | `LOAN_LIMIT` |
| R4 | A book cannot be lent when all its copies are on loan. | `NO_COPIES` |
| R5 | A student cannot borrow a book they already have. | `ALREADY_BORROWED` |
| R6 | A loan is due 14 days after it is made. | none |
| R7 | A late return costs 100 cents per day, up to 2000 cents. | none |
| R8 | A student with an unpaid fine cannot borrow. | `UNPAID_FINE` |
| R9 | A loan can be renewed once, for 14 more days, and only if it is not overdue. | `ALREADY_RENEWED`, `LOAN_OVERDUE` |
| R10 | A book with active loans cannot be deleted. | `BOOK_ON_LOAN` |

When a loan breaks several rules at once, the first one wins, in this order:
R8, R3, R5, R4.

`POST /demo/clock` moves the calendar of the API forward, so late returns can be
tested without waiting.
