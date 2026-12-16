package io.github.brunorafael7.library;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LibraryTest {

    private final Library library = new Library();

    private long book(int number, int copies) {
        return library.addBook("isbn-" + number, "Example Book " + number, copies).id();
    }

    private long student(int number) {
        return library.addStudent("demo-" + number, "Example Student " + number).id();
    }

    private static void assertRefused(String code, Executable action) {
        assertEquals(code, assertThrows(LibraryException.class, action).code());
    }

    @Test
    void isbnAndRegistrationAreUnique() {
        book(1, 1);
        assertRefused("ISBN_TAKEN", () -> book(1, 1));
        student(1);
        assertRefused("REGISTRATION_TAKEN", () -> student(1));
    }

    @Test
    void threeLoansAreAllowedAndTheFourthIsRefused() {
        long student = student(1);
        long first = library.lend(book(1, 1), student).id();
        library.lend(book(2, 1), student);
        library.lend(book(3, 1), student);
        long fourth = book(4, 1);
        assertRefused("LOAN_LIMIT", () -> library.lend(fourth, student));
        library.giveBack(first);
        library.lend(fourth, student);
    }

    @Test
    void copiesAndRepeatedLoans() {
        long book = book(1, 2);
        long student = student(1);
        library.lend(book, student);
        assertRefused("ALREADY_BORROWED", () -> library.lend(book, student));
        library.lend(book, student(2));
        assertEquals(0, library.book(book).available());
        long third = student(3);
        assertRefused("NO_COPIES", () -> library.lend(book, third));
    }

    @ParameterizedTest
    @CsvSource({"0, 0", "14, 0", "15, 100", "34, 2000", "35, 2000"})
    void fineDependsOnTheReturnDay(int days, long fine) {
        long book = book(1, 1);
        long student = student(1);
        Library.LoanView loan = library.lend(book, student);
        assertEquals("2030-01-15", loan.dueDate());
        library.advance(days);
        assertEquals(fine, library.giveBack(loan.id()).fineChargedCents());
        assertRefused("ALREADY_RETURNED", () -> library.giveBack(loan.id()));
        if (fine > 0) {
            assertRefused("UNPAID_FINE", () -> library.lend(book, student));
            library.payFine(student);
        }
        library.lend(book, student);
    }

    @Test
    void aLoanIsRenewedOnceAndBeforeItIsOverdue() {
        long student = student(1);
        long first = library.lend(book(1, 1), student).id();
        long second = library.lend(book(2, 1), student).id();
        library.advance(14);
        assertEquals("2030-01-29", library.renew(first).dueDate());
        assertRefused("ALREADY_RENEWED", () -> library.renew(first));
        library.advance(1);
        assertRefused("LOAN_OVERDUE", () -> library.renew(second));
    }

    @Test
    void aBookOnLoanCannotBeDeleted() {
        long book = book(1, 1);
        long loan = library.lend(book, student(1)).id();
        assertRefused("BOOK_ON_LOAN", () -> library.deleteBook(book));
        library.giveBack(loan);
        library.deleteBook(book);
        assertRefused("BOOK_NOT_FOUND", () -> library.book(book));
    }
}
