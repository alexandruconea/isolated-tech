package com.evefarm.pictures.account;

import com.evefarm.pictures.MarketPrices;
import com.evefarm.pictures.PublicFiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;

public final class MadeUpAccount {

    public static void write(Path catalogs, Path file, PublicFiles files, MarketPrices prices)
            throws IOException, SQLException {
        Files.copy(catalogs, file, StandardCopyOption.REPLACE_EXISTING);
        try (Book book = new Book(file, prices)) {
            Items.write(book, files);
            People.write(book);
            Hangars.write(book);
            Journals journals = new Journals(book);
            Trades trades = new Trades(book, journals);
            trades.write();
            new Missions(book, journals, trades).write();
            Bills.write(book, journals);
            journals.write();
            Hunts.write(book);
            Abyss.write(book);
            Workbench.write(book);
            Colonies.write(book);
            Mines.write(book);
            Standings.write(book);
            Training.write(book, files);
            Harbor.write(book);
            Worth.write(book);
            Choices.write(book);
            book.checkWhatIsMissing();
        }
    }

    private MadeUpAccount() {
    }
}
