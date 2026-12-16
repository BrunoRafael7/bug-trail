package io.github.brunorafael7.library;

import io.github.brunorafael7.library.Library.BookView;
import io.github.brunorafael7.library.Library.LoanView;
import io.github.brunorafael7.library.Library.ReturnView;
import io.github.brunorafael7.library.Library.StudentView;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LibraryController {

    public record BookRequest(String isbn, String title, Integer copies) {}

    public record StudentRequest(String registration, String name) {}

    public record LoanRequest(Long bookId, Long studentId) {}

    public record ClockRequest(Integer days) {}

    public record ClockView(String today) {}

    private final Library library;

    public LibraryController(Library library) {
        this.library = library;
    }

    @GetMapping("/books")
    public List<BookView> listBooks() {
        return library.books();
    }

    @PostMapping("/books")
    @ResponseStatus(HttpStatus.CREATED)
    public BookView addBook(@RequestBody BookRequest body) {
        requireText("isbn", body.isbn());
        requireText("title", body.title());
        requireRange("copies", body.copies(), 1, 1000);
        return library.addBook(body.isbn(), body.title(), body.copies());
    }

    @GetMapping("/books/{bookId}")
    public BookView getBook(@PathVariable("bookId") long bookId) {
        return library.book(bookId);
    }

    @DeleteMapping("/books/{bookId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteBook(@PathVariable("bookId") long bookId) {
        library.deleteBook(bookId);
    }

    @PostMapping("/students")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentView addStudent(@RequestBody StudentRequest body) {
        requireText("registration", body.registration());
        requireText("name", body.name());
        return library.addStudent(body.registration(), body.name());
    }

    @GetMapping("/students/{studentId}")
    public StudentView getStudent(@PathVariable("studentId") long studentId) {
        return library.student(studentId);
    }

    @PostMapping("/students/{studentId}/fine/payment")
    public StudentView payFine(@PathVariable("studentId") long studentId) {
        return library.payFine(studentId);
    }

    @PostMapping("/loans")
    @ResponseStatus(HttpStatus.CREATED)
    public LoanView lend(@RequestBody LoanRequest body) {
        if (body.bookId() == null || body.studentId() == null) {
            throw LibraryException.invalid("bookId and studentId are required");
        }
        return library.lend(body.bookId(), body.studentId());
    }

    @PostMapping("/loans/{loanId}/renewal")
    public LoanView renew(@PathVariable("loanId") long loanId) {
        return library.renew(loanId);
    }

    @PostMapping("/loans/{loanId}/return")
    public ReturnView giveBack(@PathVariable("loanId") long loanId) {
        return library.giveBack(loanId);
    }

    @PostMapping("/demo/clock")
    public ClockView advanceClock(@RequestBody ClockRequest body) {
        requireRange("days", body.days(), 1, 365);
        return new ClockView(library.advance(body.days()).toString());
    }

    @PostMapping("/demo/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset() {
        library.reset();
    }

    private static void requireText(String field, String value) {
        if (value == null || value.isEmpty()) {
            throw LibraryException.invalid(field + " is required");
        }
    }

    private static void requireRange(String field, Integer value, int min, int max) {
        if (value == null || value < min || value > max) {
            throw LibraryException.invalid(field + " must be from " + min + " to " + max);
        }
    }
}
