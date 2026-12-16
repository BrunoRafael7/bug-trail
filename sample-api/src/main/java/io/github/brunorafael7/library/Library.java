package io.github.brunorafael7.library;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;

/**
 * The library and its rules, listed in docs/rules.md.
 *
 * <p>Everything lives in memory. The library has its own calendar, so due dates and fines can be
 * tested without waiting.
 */
@Service
public class Library {

    private static final LocalDate START = LocalDate.of(2030, 1, 1);
    private static final int MAX_ACTIVE_LOANS = 3;
    private static final int LOAN_DAYS = 14;
    private static final long FINE_CENTS_PER_DAY = 100;
    private static final long MAX_FINE_CENTS = 2000;

    public record BookView(long id, String isbn, String title, int copies, int available) {}

    public record StudentView(long id, String registration, String name, long fineCents) {}

    public record LoanView(
            long id, long bookId, long studentId, String dueDate, boolean renewed, boolean returned) {}

    public record ReturnView(
            long id, long bookId, long studentId, String dueDate, boolean renewed, boolean returned,
            long fineChargedCents) {}

    private record Book(long id, String isbn, String title, int copies) {}

    private static final class Student {
        final long id;
        final String registration;
        final String name;
        long fineCents;

        Student(long id, String registration, String name) {
            this.id = id;
            this.registration = registration;
            this.name = name;
        }
    }

    private static final class Loan {
        final long id;
        final long bookId;
        final long studentId;
        LocalDate dueDate;
        boolean renewed;
        boolean returned;

        Loan(long id, long bookId, long studentId, LocalDate dueDate) {
            this.id = id;
            this.bookId = bookId;
            this.studentId = studentId;
            this.dueDate = dueDate;
        }
    }

    private final Map<Long, Book> books = new LinkedHashMap<>();
    private final Map<Long, Student> students = new LinkedHashMap<>();
    private final Map<Long, Loan> loans = new LinkedHashMap<>();
    private LocalDate today = START;
    private long lastId;

    public synchronized void reset() {
        books.clear();
        students.clear();
        loans.clear();
        today = START;
        lastId = 0;
    }

    public synchronized LocalDate advance(int days) {
        today = today.plusDays(days);
        return today;
    }

    public synchronized List<BookView> books() {
        return books.values().stream().map(this::view).toList();
    }

    public synchronized BookView book(long id) {
        return view(find(books, id, "Book"));
    }

    public synchronized BookView addBook(String isbn, String title, int copies) {
        if (books.values().stream().anyMatch(book -> book.isbn().equals(isbn))) { // R1
            throw LibraryException.ruleBroken("ISBN_TAKEN", "A book with this ISBN already exists");
        }
        Book book = new Book(++lastId, isbn, title, copies);
        books.put(book.id(), book);
        return view(book);
    }

    public synchronized void deleteBook(long id) {
        find(books, id, "Book");
        if (activeLoans(loan -> loan.bookId == id) > 0) { // R10
            throw LibraryException.ruleBroken(
                    "BOOK_ON_LOAN", "A book with active loans cannot be deleted");
        }
        books.remove(id);
    }

    public synchronized StudentView student(long id) {
        return view(find(students, id, "Student"));
    }

    public synchronized StudentView addStudent(String registration, String name) {
        if (students.values().stream().anyMatch(s -> s.registration.equals(registration))) { // R2
            throw LibraryException.ruleBroken(
                    "REGISTRATION_TAKEN", "This registration already exists");
        }
        Student student = new Student(++lastId, registration, name);
        students.put(student.id, student);
        return view(student);
    }

    public synchronized StudentView payFine(long studentId) {
        Student student = find(students, studentId, "Student");
        student.fineCents = 0;
        return view(student);
    }

    public synchronized LoanView lend(long bookId, long studentId) {
        Book book = find(books, bookId, "Book");
        Student student = find(students, studentId, "Student");
        if (student.fineCents > 0) { // R8
            throw LibraryException.ruleBroken("UNPAID_FINE", "The student has an unpaid fine");
        }
        if (activeLoans(loan -> loan.studentId == studentId) >= MAX_ACTIVE_LOANS) { // R3
            throw LibraryException.ruleBroken(
                    "LOAN_LIMIT", "The student already has " + MAX_ACTIVE_LOANS + " active loans");
        }
        if (activeLoans(loan -> loan.studentId == studentId && loan.bookId == bookId) > 0) { // R5
            throw LibraryException.ruleBroken(
                    "ALREADY_BORROWED", "The student already has this book");
        }
        if (activeLoans(loan -> loan.bookId == bookId) >= book.copies()) { // R4
            throw LibraryException.ruleBroken("NO_COPIES", "All copies of this book are on loan");
        }
        Loan loan = new Loan(++lastId, bookId, studentId, today.plusDays(LOAN_DAYS)); // R6
        loans.put(loan.id, loan);
        return view(loan);
    }

    public synchronized LoanView renew(long loanId) {
        Loan loan = findActive(loanId);
        if (loan.renewed) { // R9
            throw LibraryException.ruleBroken(
                    "ALREADY_RENEWED", "A loan can be renewed only once");
        }
        if (today.isAfter(loan.dueDate)) { // R9
            throw LibraryException.ruleBroken("LOAN_OVERDUE", "An overdue loan cannot be renewed");
        }
        loan.dueDate = loan.dueDate.plusDays(LOAN_DAYS);
        loan.renewed = true;
        return view(loan);
    }

    public synchronized ReturnView giveBack(long loanId) {
        Loan loan = findActive(loanId);
        long daysLate = Math.max(0, ChronoUnit.DAYS.between(loan.dueDate, today));
        long fine = Math.min(daysLate * FINE_CENTS_PER_DAY, MAX_FINE_CENTS); // R7
        loan.returned = true;
        find(students, loan.studentId, "Student").fineCents += fine;
        return new ReturnView(
                loan.id, loan.bookId, loan.studentId, loan.dueDate.toString(), loan.renewed, true, fine);
    }

    private Loan findActive(long id) {
        Loan loan = find(loans, id, "Loan");
        if (loan.returned) {
            throw LibraryException.ruleBroken("ALREADY_RETURNED", "This loan was already returned");
        }
        return loan;
    }

    private long activeLoans(Predicate<Loan> filter) {
        return loans.values().stream().filter(loan -> !loan.returned).filter(filter).count();
    }

    private static <T> T find(Map<Long, T> table, long id, String what) {
        T found = table.get(id);
        if (found == null) {
            throw LibraryException.notFound(what);
        }
        return found;
    }

    private BookView view(Book book) {
        int lent = (int) activeLoans(loan -> loan.bookId == book.id());
        return new BookView(book.id(), book.isbn(), book.title(), book.copies(), book.copies() - lent);
    }

    private static StudentView view(Student student) {
        return new StudentView(student.id, student.registration, student.name, student.fineCents);
    }

    private static LoanView view(Loan loan) {
        return new LoanView(
                loan.id, loan.bookId, loan.studentId, loan.dueDate.toString(), loan.renewed, loan.returned);
    }
}
