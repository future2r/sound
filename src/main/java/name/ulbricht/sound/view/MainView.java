package name.ulbricht.sound.view;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.beans.PropertyChangeEvent;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/// The main view panel of the application.
@SuppressWarnings("serial") // Swing components of this application are never serialized
public final class MainView extends JPanel {

    private static final int VIEW_BORDER_WIDTH = 12;
    private static final int LARGE_GAP = 8;
    private static final int SMALL_GAP = 4;

    /// Delay between two repaints of the scope view in milliseconds.
    private static final int REPAINT_INTERVAL = 16;

    private final MainViewModel viewModel;

    private final JLabel frequencyLabel = new JLabel();
    private final JLabel panLabel = new JLabel();
    private final JLabel volumeLabel = new JLabel();

    private final ScopeView scopeView;

    private final Timer repaintTimer;

    /// Creates a new main view and starts the tone.
    public MainView() {
        this(new MainViewModel());
    }

    /// Creates a main view for the given view model; used to render the view off-screen with a
    /// view model that plays nothing.
    ///
    /// @param viewModel the view model to show
    MainView(final MainViewModel viewModel) {
        this.viewModel = viewModel;
        this.scopeView = new ScopeView(viewModel);
        this.repaintTimer = new Timer(REPAINT_INTERVAL, _ -> this.scopeView.repaint());

        setLayout(new BorderLayout(LARGE_GAP, LARGE_GAP));
        setBorder(BorderFactory.createEmptyBorder(VIEW_BORDER_WIDTH, VIEW_BORDER_WIDTH, VIEW_BORDER_WIDTH,
                VIEW_BORDER_WIDTH));

        add(createValuePanel(), BorderLayout.NORTH);
        add(this.scopeView, BorderLayout.CENTER);
        add(createHintLabel(), BorderLayout.SOUTH);

        bindViewModel();

        // Initialize the controls after the view is shown
        SwingUtilities.invokeLater(this::initializeControls);
    }

    /// Stops the display, the tone and releases the audio output.
    public void close() {
        this.repaintTimer.stop();
        this.viewModel.close();
    }

    /// Creates the panel showing the current audio parameters.
    private JPanel createValuePanel() {
        final var valuePanel = new JPanel(new GridLayout(3, 2, LARGE_GAP, SMALL_GAP));

        valuePanel.add(new JLabel("Frequency:"));
        valuePanel.add(this.frequencyLabel);
        valuePanel.add(new JLabel("Pan:"));
        valuePanel.add(this.panLabel);
        valuePanel.add(new JLabel("Volume:"));
        valuePanel.add(this.volumeLabel);

        return valuePanel;
    }

    /// Creates the label explaining the controls.
    private JLabel createHintLabel() {
        return new JLabel("Move the pointer over the curves to change pitch and panning, "
                + "turn the mouse wheel to change the volume.");
    }

    /// Binds the view model to the UI components.
    private void bindViewModel() {
        // Listen for view model property changes
        this.viewModel.addPropertyChangeListener(this::onViewModelPropertyChanged);

        // Track the pointer on the control surface. The listeners belong to the surface rather than
        // to the view, because Swing delivers a mouse event to the innermost component only and does
        // not pass it on to the parent.
        this.scopeView.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(final MouseEvent event) {
                updatePointer(event);
            }

            @Override
            public void mouseDragged(final MouseEvent event) {
                updatePointer(event);
            }
        });

        // Turning the wheel away from the user yields a negative rotation but should raise the volume
        this.scopeView.addMouseWheelListener(event -> this.viewModel.changeVolume(-event.getWheelRotation()));

        // Keep the pointer position applied while a button is pressed on the surface
        this.scopeView.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(final MouseEvent event) {
                updatePointer(event);
            }
        });
    }

    /// Handles view model property changes.
    ///
    /// @param event the property change event
    private void onViewModelPropertyChanged(final PropertyChangeEvent event) {
        switch (event.getPropertyName()) {
            case MainViewModel.PROPERTY_FREQUENCY -> this.frequencyLabel.setText(this.viewModel.getFrequencyText());
            case MainViewModel.PROPERTY_PAN -> this.panLabel.setText(this.viewModel.getPanText());
            case MainViewModel.PROPERTY_VOLUME -> this.volumeLabel.setText(this.viewModel.getVolumeText());
            default -> {
            }
        }
    }

    /// Initializes the controls after the view is shown.
    private void initializeControls() {
        this.frequencyLabel.setText(this.viewModel.getFrequencyText());
        this.panLabel.setText(this.viewModel.getPanText());
        this.volumeLabel.setText(this.viewModel.getVolumeText());

        this.repaintTimer.start();
    }

    /// Applies the pointer position of a mouse event to the view model.
    ///
    /// @param event the mouse event
    private void updatePointer(final MouseEvent event) {
        final var width = this.scopeView.getWidth() - 1;
        final var height = this.scopeView.getHeight() - 1;
        if (width <= 0 || height <= 0) {
            return;
        }

        this.viewModel.setPointer((double) event.getX() / width, (double) event.getY() / height);
    }
}
