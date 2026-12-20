package com.superorbs.overlay;

import com.superorbs.SuperOrbsConfig;
import static com.superorbs.layout.CanvasPlacement.clamp;
import com.superorbs.nativeorbs.GameParts;
import com.superorbs.render.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.input.*;
import net.runelite.client.ui.overlay.*;
import net.runelite.api.gameval.InterfaceID.*;
import static javax.swing.SwingUtilities.*;
import com.superorbs.render.OrbPainter;
import com.superorbs.render.OrbShape;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.swing.SwingUtilities;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseListener;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Optional eye beside the minimap. Its only action flips this plugin's Hide minimap setting. */
public final class MinimapEyeOverlay extends Overlay
{
	private static final int SIZE = 20;
	private static final int[] NATIVE_CONTROLS = {
		Orbs.XP_DROPS, Orbs.WORLDMAP, Orbs.WIKI, Orbs.ORB_STORE,
		Orbs.ORB_HEALTH, Orbs.ORB_PRAYER, Orbs.ORB_RUNENERGY, Orbs.ORB_SPECENERGY,
		OrbsNomap.XP_DROPS, OrbsNomap.WORLDMAP, OrbsNomap.WIKI, OrbsNomap.ORB_STORE,
		OrbsNomap.ORB_HEALTH, OrbsNomap.ORB_PRAYER, OrbsNomap.ORB_RUNENERGY, OrbsNomap.ORB_SPECENERGY};
	private static final Color BACKGROUND = new Color(22, 19, 15, 224);
	private static final Color INK = new Color(231, 217, 181);
	private static final BasicStroke STROKE = new BasicStroke(1.4f);
	private static final Path2D EYE = new Path2D.Double();

	static
	{
		EYE.moveTo(3, 10);
		EYE.quadTo(10, 2, 17, 10);
		EYE.quadTo(10, 18, 3, 10);
		EYE.closePath();
	}

	private final Client client;
	private final SuperOrbsConfig config;
	private final Supplier<Collection<Rectangle>> rings;
	private final Supplier<OrbShape> shape;
	private final Runnable toggle;
	/** The game's own eye (the ground-items visibility toggle, as Compact Orbs uses): open = minimap shown, crossed = hidden. */
	private final GameSprites sprites;
	private volatile Rectangle hit;
	private volatile long hitGeneration;
	/** Where the minimap sat the last time it was shown: the eye keeps that place while the map is hidden, so it never jumps. */
	private Rectangle shownAnchor;
	private int anchorId;
	/** The canvas size when {@link #shownAnchor} was taken. */
	private Dimension shownCanvas;
	public java.util.function.Consumer<Overlay> save;
	private Point origin;

	// Keep the original RuneLite origin fixed across all mouse events between rendered frames.
	void begin()
	{
		var p = getPreferredLocation();
		var b = getBounds();
		origin = p == null ? new Point() : new Point(b.x - p.x, b.y - p.y);
	}

	private boolean pressed;
	private boolean rightPressed;
	private boolean clicked;
	/** Compact Orbs parity (tester 2026-12-12): the eye dims while the mouse is over it. */
	static final float HOVER_ALPHA = 0.6f;
	private final MouseListener mouse = new MouseAdapter() {
		@Override
		public MouseEvent mousePressed(MouseEvent event)
		{
			if (isRightMouseButton(event) && !event.isAltDown() && !client.isMenuOpen() && inside(event))
			{
				// tester 2026-12-12: a right-click here opened the game's menu of the world under the eye, and the eye
				// steps away while a menu is open, so it seemed to vanish; the eye has no menu, the press is its own
				rightPressed = true;
				event.consume();
				return event;
			}
			if (isLeftMouseButton(event))
			{
				clicked = false;
				pressed = !event.isAltDown() && !client.isMenuOpen() && inside(event);
				if (pressed)
					event.consume();
			}
			return event;
		}

		@Override
		public MouseEvent mouseReleased(MouseEvent event)
		{
			if (rightPressed && isRightMouseButton(event))
			{
				rightPressed = false;
				event.consume();
				return event;
			}
			if (pressed && isLeftMouseButton(event))
			{
				pressed = false;
				clicked = true;
				event.consume();
				if (!client.isMenuOpen() && inside(event))
					toggle.run();
			}
			return event;
		}

		@Override
		public MouseEvent mouseClicked(MouseEvent event)
		{
			if (clicked && isLeftMouseButton(event))
			{
				clicked = false;
				event.consume();
			}
			return event;
		}
	};

	public MinimapEyeOverlay(Client client, SuperOrbsConfig config, Supplier<Collection<Rectangle>> rings, Runnable toggle)
	{
		this(client, config, rings, toggle, null);
	}

	public MinimapEyeOverlay(Client client, SuperOrbsConfig config, Supplier<Collection<Rectangle>> rings, Runnable toggle,
							 GameSprites sprites)
	{
		this(client, config, rings, toggle, sprites, () -> OrbShape.forLook(config.look()));
	}

	public MinimapEyeOverlay(Client client, SuperOrbsConfig config, Supplier<Collection<Rectangle>> rings, Runnable toggle,
							 GameSprites sprites, Supplier<OrbShape> shape)
	{
		this.sprites = sprites;
		this.client = client;
		this.config = config;
		this.rings = rings;
		this.shape = shape;
		this.toggle = toggle;
		setPosition(OverlayPosition.DETACHED);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
	}

	public MouseListener mouse()
	{
		return mouse;
	}

	private boolean inside(MouseEvent event)
	{
		var previous = hit;
		return previous != null && config.minimapToggleButton() && client.getGameState() == GameState.LOGGED_IN && previous.contains(event.getPoint());
	}

	public synchronized void invalidateHit()
	{
		hitGeneration++;
		hit = null;
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		long generation = hitGeneration;
		var next = paintEye(g);
		synchronized (this)
		{
			if (generation == hitGeneration)
				hit = next;
			if (generation != hitGeneration || next == null)
			{
				getBounds().setSize(0, 0);
				return null;
			}
			getBounds().setBounds(next);
			getBounds().grow(2, 2);
		}
		return getBounds().getSize();
	}

	private Rectangle paintEye(Graphics2D g)
	{
		if (!config.minimapToggleButton() || client.getGameState() != GameState.LOGGED_IN || client.isMenuOpen())
		{
			// C1: the eye is always-on-top; it steps away while the game's menu is open instead of covering entries
			return null;
		}
		int id = !client.isResized() ? Toplevel.MINIMAP
				 : client.getVarbitValue(VarbitID.RESIZABLE_STONE_ARRANGEMENT) == 0
					 ? ToplevelOsrsStretch.MINIMAP
					 : ToplevelPreEoc.MINIMAP;
		var map = client.getWidget(id);
		var canvas = client.getRealDimensions();
		if (canvas == null)
			return null;
		var anchor = map == null ? null : map.getBounds();
		// A hidden widget can briefly lose its bounds. Keep the first usable anchor even on a hidden login.
		if (config.hideMinimap() && anchorId == id && shownAnchor != null)
		{
			if (canvas.width != shownCanvas.width)
			{
				// Fable review m5: the window changed while the minimap was hidden: the minimap sits in the top-right
				// corner, so its remembered spot moves with the right edge
				shownAnchor.translate(canvas.width - shownCanvas.width, 0);
				shownCanvas = new Dimension(canvas);
			}
			if (shownAnchor.x >= 0 && canvas.width >= shownAnchor.x + shownAnchor.width
				&& canvas.height >= shownAnchor.y + shownAnchor.height)
			{
				anchor = shownAnchor;
			}
		}
		if (anchor == null || anchor.isEmpty())
			return null;
		if (anchor != shownAnchor)
		{
			anchorId = id;
			shownAnchor = new Rectangle(anchor);
			shownCanvas = new Dimension(canvas);
		}
		var occupied = rings.get();
		var compass = GameParts.compassBounds(client);
		var drawnShape = shape.get();
		int x = anchor.x >= SIZE + 4 ? anchor.x - SIZE - 4 : anchor.x + anchor.width + 4;
		var box = new Rectangle(x, anchor.y + 24, SIZE, SIZE);
		boolean moved = getPreferredLocation() != null;
		if (moved)
			box.setLocation(getBounds().x + 2, getBounds().y + 2);
		while (moved || box.y <= anchor.y + anchor.height)
		{
			if (moved || free(box, occupied, compass, canvas, drawnShape))
			{
				var origin = g.getTransform();
				var eye = (Graphics2D) g.create(box.x - (int) (origin.getTranslateX() / origin.getScaleX()), box.y - (int) (origin.getTranslateY() / origin.getScaleY()), SIZE, SIZE);
				try
				{
					var mouse = client.getMouseCanvasPosition();
					if (mouse != null && box.contains(mouse.getX(), mouse.getY()))
					{
						eye.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, HOVER_ALPHA));
					}
					var sprite = gameEye(config.hideMinimap());
					if (sprite != null)
					{
						eye.drawImage(sprite, (SIZE - sprite.getWidth()) / 2, (SIZE - sprite.getHeight()) / 2, null);
						return box;
					}
					eye.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
					eye.setColor(BACKGROUND);
					eye.fillRoundRect(0, 0, SIZE, SIZE, 6, 6);
					eye.setColor(INK);
					eye.setStroke(STROKE);
					eye.draw(EYE);
					eye.fillOval(8, 8, 4, 4);
					if (config.hideMinimap())
						eye.drawLine(5, 16, 15, 4);
				}
				finally
				{
					eye.dispose();
				}
				return box;
			}
			box.y += SIZE + 2;
		}
		return null;
	}

	/** The game's eye sprite (a resource pack's when one replaces it); null until loaded (the drawn eye stands in). */
	private java.awt.image.BufferedImage gameEye(boolean hidden)
	{
		return sprites == null ? null : sprites.get(hidden ? SpriteID.GroundItemsVisibility._1 : SpriteID.GroundItemsVisibility._0);
	}

	private boolean free(Rectangle box, Collection<Rectangle> occupied, List<Rectangle> compass,
		Dimension canvas, OrbShape drawnShape)
	{
		if (box.x < 0 || box.y < 0 || box.x + box.width > canvas.width || box.y + box.height > canvas.height)
			return false;
		for (Rectangle control : compass)
		{
			if (box.intersects(control))
				return false;
		}
		for (Rectangle ring : occupied)
		{
			int reach = OrbPainter.outerReach(ring.width / 2);
			// Keep the original padded clearance for circular orbs, including their label space.
			var clearance = drawnShape == OrbShape.CIRCLE ? OrbShape.SQUARE : drawnShape;
			if (clearance.intersects(ring, box, reach))
				return false;
		}
		for (int id : NATIVE_CONTROLS)
		{
			var widget = client.getWidget(id);
			if (widget != null && !widget.isHidden() && widget.getOpacity() != 255)
			{
				var nativeBounds = widget.getBounds();
				if (nativeBounds != null && box.intersects(nativeBounds))
					return false;
			}
		}
		return true;
	}
}
