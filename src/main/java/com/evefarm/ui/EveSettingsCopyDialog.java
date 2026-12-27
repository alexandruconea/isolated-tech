package com.evefarm.ui;

import com.evefarm.AppContext;
import com.evefarm.model.EveCharacter;
import com.evefarm.service.EntityNameCacheService;
import com.evefarm.service.EveSettingsService;
import com.evefarm.service.EveSettingsService.CopyRequest;
import com.evefarm.service.EveSettingsService.CopyResult;
import com.evefarm.service.EveSettingsService.Profile;
import com.evefarm.service.EveSettingsService.ScanResult;
import com.evefarm.service.EveSettingsService.SettingsFile;
import com.evefarm.util.Platform;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GraphicsConfiguration;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.font.FontRenderContext;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public final class EveSettingsCopyDialog extends JDialog {

    private static final Logger LOG = Logger.getLogger(EveSettingsCopyDialog.class.getName());
    private static final DateTimeFormatter MODIFIED_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final String HOW_IT_WORKS = "Select a source and a target. Isolated Tech creates a verified "
            + "backup before replacing an existing file. Keep EVE Online closed during the operation.";

    private record Answer<T>(T value, String problem) {
    }

    private final EveSettingsService settingsService;
    private final EntityNameCacheService names;
    private final Long preferredSourceId;
    private final Map<Long, String> characterNames = new HashMap<>();
    private volatile Map<Long, List<Long>> accountCharacters = Map.of();

    private final JTextField directoryField = new JTextField();
    private final JComboBox<Profile> sourceProfile = new JComboBox<>();
    private final JComboBox<CharacterChoice> sourceCharacter = new JComboBox<>();
    private final JComboBox<Profile> targetProfile = new JComboBox<>();
    private final JComboBox<CharacterChoice> targetCharacter = new JComboBox<>();
    private final JCheckBox includeAccount = new JCheckBox("Also copy keyboard shortcuts");
    private final JComboBox<AccountChoice> sourceAccount = new JComboBox<>();
    private final JComboBox<AccountChoice> targetAccount = new JComboBox<>();
    private final JLabel accountHint = new JLabel(" ");
    private final JTextArea status = new JTextArea();
    private final JButton copyButton = new JButton("Copy Settings", Icons.SWAP);
    private final JButton browseButton = new JButton("Browse...");
    private final JButton rescanButton = new JButton("Rescan", Icons.REFRESH);
    private final JButton closeButton = new JButton("Close", Icons.CANCEL);
    private final AtomicInteger generation = new AtomicInteger();

    private ScanResult scan;
    private SwingWorker<CopyResult, Void> copyWorker;
    private SwingWorker<Map<Long, String>, Void> nameWorker;
    private boolean updating;
    private boolean reading;

    public EveSettingsCopyDialog(Window owner, AppContext appContext, Long preferredSourceId) {
        this(owner, appContext.eveSettingsService, appContext.entityNameCacheService,
                appContext.characterService.listCharacters(), preferredSourceId);
    }

    EveSettingsCopyDialog(Window owner, EveSettingsService settingsService, EntityNameCacheService names,
                          List<EveCharacter> characters, Long preferredSourceId) {
        super(owner, "Copy EVE Settings", ModalityType.APPLICATION_MODAL);
        this.settingsService = settingsService;
        this.names = names;
        this.preferredSourceId = preferredSourceId;
        characters.forEach(character -> characterNames.put(character.characterId(), character.characterName()));
        buildUi();
        loadProfiles(HOW_IT_WORKS);
        pack();
        setMinimumSize(new Dimension(690, getHeight()));
        setLocationRelativeTo(owner);
    }

    private void fitAccountChoices() {
        int shortBy = Math.max(shortBy(sourceAccount), shortBy(targetAccount));
        if (shortBy <= 0 || !isDisplayable()) {
            return;
        }
        GraphicsConfiguration screen = getGraphicsConfiguration();
        Insets taskbar = Toolkit.getDefaultToolkit().getScreenInsets(screen);
        Rectangle bounds = screen.getBounds();
        int left = bounds.x + taskbar.left;
        int usableWidth = bounds.width - taskbar.left - taskbar.right;
        int width = Math.min(getWidth() + shortBy, usableWidth);
        int x = Math.clamp(getX() - (width - getWidth()) / 2, left, left + usableWidth - width);
        setBounds(x, getY(), width, getHeight());
        validate();
    }

    private static int shortBy(JComboBox<?> combo) {
        Font font = combo.getFont();
        FontMetrics layout = combo.getFontMetrics(font);
        FontRenderContext screen = new FontRenderContext(combo.getGraphicsConfiguration().getDefaultTransform(),
                true, false);
        int widerOnScreen = 0;
        for (int index = 0; index < combo.getItemCount(); index++) {
            String text = String.valueOf(combo.getItemAt(index));
            int onScreen = (int) Math.ceil(font.getStringBounds(text, screen).getWidth());
            widerOnScreen = Math.max(widerOnScreen, onScreen - layout.stringWidth(text));
        }
        return combo.getUI().getPreferredSize(combo).width + widerOnScreen - combo.getWidth();
    }

    private void buildUi() {
        directoryField.setEditable(false);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(4, 0, 4, 8);
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.anchor = GridBagConstraints.WEST;

        addRow(form, constraints, 0, "EVE settings folder:", directoryField,
                ButtonSizing.row(4, browseButton, rescanButton));
        addRow(form, constraints, 1, "Source launcher profile:", sourceProfile, null);
        addRow(form, constraints, 2, "Source character:", sourceCharacter, null);
        addRow(form, constraints, 3, "Target launcher profile:", targetProfile, null);
        addRow(form, constraints, 4, "Target character:", targetCharacter, null);

        constraints.gridx = 1;
        constraints.gridy = 5;
        constraints.gridwidth = 2;
        includeAccount.setToolTipText("Copies the account-wide settings too (the core_user file), such as "
                + "keyboard shortcuts");
        form.add(includeAccount, constraints);
        constraints.gridwidth = 1;

        addRow(form, constraints, 6, "Source account file:", sourceAccount, null);
        addRow(form, constraints, 7, "Target account file:", targetAccount, null);

        constraints.gridx = 1;
        constraints.gridy = 8;
        constraints.gridwidth = 2;
        accountHint.putClientProperty("html.disable", Boolean.TRUE);
        form.add(accountHint, constraints);
        constraints.gridwidth = 1;

        TextAreaStyler.informational(status);
        status.setRows(5);
        status.setBorder(BorderFactory.createEmptyBorder());
        JScrollPane statusScroll = new JScrollPane(status);
        statusScroll.setBorder(null);
        statusScroll.setPreferredSize(new Dimension(650, 100));

        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.add(form, BorderLayout.CENTER);
        content.add(statusScroll, BorderLayout.SOUTH);
        Dialogs.fill(this, content, Dialogs.confirming(this, copyButton, closeButton));

        browseButton.addActionListener(e -> browse());
        rescanButton.addActionListener(e -> loadProfiles(HOW_IT_WORKS));
        sourceProfile.addActionListener(e -> profilesChanged());
        targetProfile.addActionListener(e -> profilesChanged());
        ComboFilter.install(sourceCharacter);
        ComboFilter.install(targetCharacter);
        sourceCharacter.addActionListener(e -> sourceCharacterChanged());
        targetCharacter.addActionListener(e -> targetCharacterChanged());
        includeAccount.addActionListener(e -> updateControls());
        sourceAccount.addActionListener(e -> updateControls());
        targetAccount.addActionListener(e -> updateControls());
        copyButton.addActionListener(e -> copySettings());
        closeButton.addActionListener(e -> {
            if (copyWorker == null || copyWorker.isDone()) {
                dispose();
            }
        });
    }

    private static void addRow(JPanel panel, GridBagConstraints constraints, int row, String label,
                               Component field, Component trailing) {
        constraints.gridy = row;
        constraints.gridx = 0;
        constraints.weightx = 0;
        panel.add(new JLabel(label), constraints);

        constraints.gridx = 1;
        constraints.weightx = 1;
        if (field instanceof JComponent input) {
            ComboSizing.input(input);
        }
        panel.add(field, constraints);

        if (trailing != null) {
            constraints.gridx = 2;
            constraints.weightx = 0;
            constraints.insets = new Insets(4, 0, 4, 0);
            panel.add(trailing, constraints);
            constraints.insets = new Insets(4, 0, 4, 8);
        }
    }

    private void browse() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select the EVE folder ending in _tranquility");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setFileHidingEnabled(false);
        if (scan != null) {
            chooser.setCurrentDirectory(scan.settingsRoot().toFile());
        }
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            useFolder(chooser.getSelectedFile().toPath());
        }
    }

    void useFolder(Path chosen) {
        read(() -> {
            settingsService.setSettingsDirectory(chosen);
            return answer(settingsService::scan);
        }, "the chosen EVE settings folder", folder -> {
            if (folder.problem() == null) {
                show(folder.value(), HOW_IT_WORKS);
            } else {
                showError("Invalid EVE settings folder", folder.problem());
            }
        });
    }

    private void loadProfiles(String whenFound) {
        status.setText("Looking for EVE's settings on this computer...");
        read(settingsService::scan, "the EVE settings profiles", found -> show(found, whenFound));
    }

    private <T> void read(Callable<T> work, String what, Consumer<Answer<T>> then) {
        reading = true;
        updateControls();
        BackgroundLoader.load(generation, () -> answer(work), answer -> {
            reading = false;
            if (isDisplayable()) {
                then.accept(answer);
            }
            updateControls();
        }, what);
    }

    private static <T> Answer<T> answer(Callable<T> work) {
        try {
            return new Answer<>(work.call(), null);
        } catch (Exception e) {
            return new Answer<>(null, Objects.requireNonNullElse(e.getMessage(), e.toString()));
        }
    }

    private void show(Answer<ScanResult> found, String whenFound) {
        scan = found.value();
        if (scan == null) {
            directoryField.setText("");
            clearChoices();
            status.setText(found.problem() + "\nUse Browse to select the folder whose name ends in _tranquility."
                    + (Platform.isLinux() ? " It is inside EVE's Proton or Wine folder, under "
                    + "drive_c/users/<user>/AppData/Local/CCP/EVE." : ""));
            return;
        }
        directoryField.setText(scan.settingsRoot().toString());
        updating = true;
        sourceProfile.removeAllItems();
        targetProfile.removeAllItems();
        for (Profile profile : scan.profiles()) {
            sourceProfile.addItem(profile);
            targetProfile.addItem(profile);
        }
        int preferredProfile = profileContaining(preferredSourceId);
        if (preferredProfile >= 0) {
            sourceProfile.setSelectedIndex(preferredProfile);
            targetProfile.setSelectedIndex(preferredProfile);
        }
        updating = false;
        profilesChanged();
        fitAccountChoices();
        status.setText(whenFound);
        resolveMetadata();
    }

    private void resolveMetadata() {
        Set<Long> missingIds = scan.profiles().stream()
                .flatMap(profile -> profile.characterFiles().stream())
                .map(SettingsFile::id)
                .filter(id -> !characterNames.containsKey(id))
                .collect(Collectors.toSet());
        if (nameWorker != null && !nameWorker.isDone()) {
            nameWorker.cancel(true);
        }
        nameWorker = new SwingWorker<>() {
            @Override
            protected Map<Long, String> doInBackground() {
                accountCharacters = settingsService.findAccountCharacters();
                Set<Long> idsToResolve = new HashSet<>(missingIds);
                accountCharacters.values().forEach(idsToResolve::addAll);
                idsToResolve.removeAll(characterNames.keySet());
                return names.resolveEntityNames(idsToResolve);
            }

            @Override
            protected void done() {
                if (isCancelled()) {
                    return;
                }
                try {
                    get().forEach((id, name) -> {
                        if (name != null && !name.isBlank() && !name.equals("#" + id)) {
                            characterNames.put(id, name);
                        }
                    });
                    profilesChanged();
                    fitAccountChoices();
                } catch (Exception e) {
                    LOG.log(Level.FINE, "Could not resolve EVE character names", e);
                } finally {
                    nameWorker = null;
                }
            }
        };
        nameWorker.execute();
    }

    private int profileContaining(Long characterId) {
        if (characterId == null || scan == null) {
            return -1;
        }
        for (int index = 0; index < scan.profiles().size(); index++) {
            if (scan.profiles().get(index).characterFiles().stream().anyMatch(file -> file.id() == characterId)) {
                return index;
            }
        }
        return -1;
    }

    private void profilesChanged() {
        if (updating) {
            return;
        }
        updating = true;
        CharacterChoice oldSource = (CharacterChoice) sourceCharacter.getSelectedItem();
        CharacterChoice oldTarget = (CharacterChoice) targetCharacter.getSelectedItem();
        AccountChoice oldSourceAccount = (AccountChoice) sourceAccount.getSelectedItem();
        AccountChoice oldTargetAccount = (AccountChoice) targetAccount.getSelectedItem();

        sourceCharacter.removeAllItems();
        Profile source = (Profile) sourceProfile.getSelectedItem();
        if (source != null) {
            source.characterFiles().stream()
                    .map(this::characterChoice)
                    .sorted(Comparator.comparing(CharacterChoice::toString, String.CASE_INSENSITIVE_ORDER))
                    .forEach(sourceCharacter::addItem);
        }
        if (oldSource != null) {
            selectCharacter(sourceCharacter, oldSource.id());
        } else {
            selectCharacter(sourceCharacter, preferredSourceId);
        }

        refillAccounts(sourceAccount, source, oldSourceAccount);
        refillTargetCharacters(oldTarget);
        Profile target = (Profile) targetProfile.getSelectedItem();
        refillAccounts(targetAccount, target, oldTargetAccount);
        updating = false;
        matchAccounts();
        updateControls();
    }

    private void sourceCharacterChanged() {
        if (updating) {
            return;
        }
        updating = true;
        CharacterChoice oldTarget = (CharacterChoice) targetCharacter.getSelectedItem();
        refillTargetCharacters(oldTarget);
        updating = false;
        matchAccounts();
        updateControls();
    }

    private void targetCharacterChanged() {
        if (updating) {
            return;
        }
        matchAccounts();
        updateControls();
    }

    private void matchAccounts() {
        CharacterChoice source = (CharacterChoice) sourceCharacter.getSelectedItem();
        CharacterChoice target = (CharacterChoice) targetCharacter.getSelectedItem();
        Long from = source == null ? null : accountOf(accountCharacters, source.id());
        Long to = target == null ? null : accountOf(accountCharacters, target.id());
        boolean fromListed = from != null && selectAccount(sourceAccount, from);
        boolean toListed = to != null && selectAccount(targetAccount, to);
        boolean sameProfile = sourceProfile.getSelectedItem() == targetProfile.getSelectedItem();
        if (source == null || target == null) {
            accountHint.setText(" ");
        } else if (from != null && from.equals(to) && sameProfile) {
            includeAccount.setSelected(false);
            accountHint.setText("Both characters are on account " + from
                    + ", so they already share keyboard shortcuts.");
        } else if (fromListed && toListed) {
            includeAccount.setSelected(true);
            accountHint.setText(from.equals(to)
                    ? "Keyboard shortcuts are saved per account and launcher profile: they will be copied to "
                    + "account " + to + " in the target profile."
                    : "Keyboard shortcuts are saved per account: they will be copied from account " + from
                    + " to account " + to + ".");
        } else {
            accountHint.setText("Keyboard shortcuts are saved per account. Pick the two characters' account files "
                    + "to copy them.");
        }
    }

    static Long accountOf(Map<Long, List<Long>> accountCharacters, long characterId) {
        for (Map.Entry<Long, List<Long>> account : accountCharacters.entrySet()) {
            if (account.getValue().contains(characterId)) {
                return account.getKey();
            }
        }
        return null;
    }

    private static boolean selectAccount(JComboBox<AccountChoice> combo, long accountId) {
        for (int index = 0; index < combo.getItemCount(); index++) {
            if (combo.getItemAt(index).id() == accountId) {
                combo.setSelectedIndex(index);
                return true;
            }
        }
        return false;
    }

    private void refillTargetCharacters(CharacterChoice previous) {
        targetCharacter.removeAllItems();
        Profile profile = (Profile) targetProfile.getSelectedItem();
        CharacterChoice source = (CharacterChoice) sourceCharacter.getSelectedItem();
        if (profile == null) {
            return;
        }
        Map<Long, CharacterChoice> choices = new LinkedHashMap<>();
        profile.characterFiles().forEach(file -> choices.put(file.id(), characterChoice(file)));
        characterNames.forEach((id, name) -> choices.putIfAbsent(id, new CharacterChoice(id, name,
                profile.directory().resolve("core_char_" + id + ".dat"), false)));
        choices.values().stream()
                .filter(choice -> source == null || choice.id() != source.id())
                .sorted(Comparator.comparing(CharacterChoice::toString, String.CASE_INSENSITIVE_ORDER))
                .forEach(targetCharacter::addItem);
        if (previous != null) {
            selectCharacter(targetCharacter, previous.id());
        }
    }

    private void refillAccounts(JComboBox<AccountChoice> combo, Profile profile, AccountChoice previous) {
        combo.removeAllItems();
        if (profile == null) {
            return;
        }
        profile.accountFiles().stream()
                .map(file -> new AccountChoice(file, accountCharacterNames(file.id())))
                .sorted(Comparator.comparingLong(AccountChoice::id))
                .forEach(combo::addItem);
        if (previous != null) {
            for (int index = 0; index < combo.getItemCount(); index++) {
                if (combo.getItemAt(index).id() == previous.id()) {
                    combo.setSelectedIndex(index);
                    break;
                }
            }
        }
    }

    private CharacterChoice characterChoice(SettingsFile file) {
        return new CharacterChoice(file.id(), characterName(file.id()), file.path(), true);
    }

    private String characterName(long id) {
        return characterNames.getOrDefault(id, "Character #" + id);
    }

    private String accountCharacterNames(long accountId) {
        return accountCharacters.getOrDefault(accountId, List.of()).stream()
                .map(this::characterName)
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.joining(", "));
    }

    private static void selectCharacter(JComboBox<CharacterChoice> combo, Long id) {
        if (id == null) {
            return;
        }
        for (int index = 0; index < combo.getItemCount(); index++) {
            if (combo.getItemAt(index).id() == id) {
                combo.setSelectedIndex(index);
                return;
            }
        }
    }

    private void updateControls() {
        boolean accountsAvailable = sourceAccount.getItemCount() > 0 && targetAccount.getItemCount() > 0;
        if (!accountsAvailable) {
            includeAccount.setSelected(false);
        }
        includeAccount.setEnabled(accountsAvailable && !isBusy());
        sourceAccount.setEnabled(includeAccount.isSelected() && !isBusy());
        targetAccount.setEnabled(includeAccount.isSelected() && !isBusy());
        sourceAccount.setToolTipText(fullText(sourceAccount.getSelectedItem()));
        targetAccount.setToolTipText(fullText(targetAccount.getSelectedItem()));
        boolean valid = scan != null && sourceCharacter.getSelectedItem() != null
                && targetCharacter.getSelectedItem() != null
                && (!includeAccount.isSelected()
                    || (sourceAccount.getSelectedItem() != null && targetAccount.getSelectedItem() != null));
        copyButton.setEnabled(valid && !isBusy() && !reading);
        browseButton.setEnabled(!isBusy());
        rescanButton.setEnabled(!isBusy());
        closeButton.setEnabled(!isBusy());
        sourceProfile.setEnabled(!isBusy());
        targetProfile.setEnabled(!isBusy());
        sourceCharacter.setEnabled(!isBusy());
        targetCharacter.setEnabled(!isBusy());
    }

    private void copySettings() {
        Profile sourceProfileValue = (Profile) sourceProfile.getSelectedItem();
        CharacterChoice source = (CharacterChoice) sourceCharacter.getSelectedItem();
        CharacterChoice target = (CharacterChoice) targetCharacter.getSelectedItem();
        if (scan == null || sourceProfileValue == null || source == null || target == null) {
            return;
        }
        AccountChoice fromAccount = includeAccount.isSelected() ? (AccountChoice) sourceAccount.getSelectedItem() : null;
        AccountChoice toAccount = includeAccount.isSelected() ? (AccountChoice) targetAccount.getSelectedItem() : null;

        StringBuilder message = new StringBuilder("Copy all character settings from ")
                .append(source).append(" to ").append(target).append("?\n\n")
                .append("The target character file will be replaced.");
        if (!target.exists()) {
            message.append(" It will be created because it does not exist yet.");
        }
        if (fromAccount != null && toAccount != null) {
            message.append("\n\nKeyboard shortcuts and other account settings will also be copied from account ")
                    .append(fromAccount.id()).append(" to account ").append(toAccount.id())
                    .append(". This affects every character on the target account.");
        } else {
            message.append("\n\nKeyboard shortcuts will not be copied: they are saved per account.");
        }
        message.append("\n\nEVE Online must remain closed. Existing targets are backed up automatically.");
        if (JOptionPane.showConfirmDialog(this, message.toString(), "Confirm settings copy",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return;
        }

        CopyRequest request = new CopyRequest(scan.settingsRoot(), source.path(), target.path(),
                fromAccount == null ? null : fromAccount.file().path(),
                toAccount == null ? null : toAccount.file().path());
        status.setText("Copying and verifying EVE settings...");
        copyWorker = new SwingWorker<>() {
            @Override
            protected CopyResult doInBackground() throws Exception {
                return settingsService.copy(request);
            }

            @Override
            protected void done() {
                try {
                    CopyResult result = get();
                    String backup = result.backupDirectory()
                            .map(path -> "\nBackup: " + path)
                            .orElse("\nNo previous target files needed a backup.");
                    String shortcuts = fromAccount != null && toAccount != null
                            && !fromAccount.file().path().equals(toAccount.file().path())
                            ? "\nKeyboard shortcuts were copied with the account settings."
                            : "\nKeyboard shortcuts were not copied - they are saved per account.";
                    loadProfiles("Settings copied and verified successfully." + shortcuts + backup);
                    JOptionPane.showMessageDialog(EveSettingsCopyDialog.this,
                            "EVE settings were copied successfully." + shortcuts + backup,
                            "Settings copied", JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception e) {
                    Throwable cause = e.getCause() != null ? e.getCause() : e;
                    LOG.log(Level.WARNING, "Copying EVE settings failed", cause);
                    showError("Copying failed", cause.getMessage());
                    status.setText("Copying failed. Existing files were left unchanged or restored from backup.\n"
                            + cause.getMessage());
                } finally {
                    copyWorker = null;
                    updateControls();
                }
            }
        };
        copyWorker.execute();
        updateControls();
    }

    private static String fullText(Object choice) {
        return choice == null ? null : choice.toString();
    }

    private boolean isBusy() {
        return copyWorker != null && !copyWorker.isDone();
    }

    private void clearChoices() {
        updating = true;
        sourceProfile.removeAllItems();
        targetProfile.removeAllItems();
        sourceCharacter.removeAllItems();
        targetCharacter.removeAllItems();
        sourceAccount.removeAllItems();
        targetAccount.removeAllItems();
        updating = false;
    }

    private void showError(String title, String problem) {
        JOptionPane.showMessageDialog(this, problem, title, JOptionPane.ERROR_MESSAGE);
    }

    private record CharacterChoice(long id, String name, Path path, boolean exists) {
        @Override
        public String toString() {
            return name + " (" + id + ")" + (exists ? "" : " - new settings file");
        }
    }

    private record AccountChoice(SettingsFile file, String characterNames) {
        long id() {
            return file.id();
        }

        @Override
        public String toString() {
            String characters = characterNames.isBlank() ? "" : " - " + characterNames;
            return "Account " + id() + characters + " - modified " + MODIFIED_FORMAT.format(file.modifiedAt());
        }
    }
}
