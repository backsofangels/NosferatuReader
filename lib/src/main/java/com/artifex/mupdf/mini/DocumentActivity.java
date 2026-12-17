package com.artifex.mupdf.mini;

import com.artifex.mupdf.fitz.*;
import com.artifex.mupdf.fitz.android.*;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.FileUriExposedException;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import android.content.IntentFilter;
import android.os.BatteryManager;
import android.view.LayoutInflater;
import android.widget.FrameLayout;
import android.view.ViewGroup;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.FilenameFilter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Stack;

public class DocumentActivity extends Activity
{
	private final String APP = "MuPDF";

	public final int NAVIGATE_REQUEST = 1;

	protected final int MAXIMUM_OUTLINE_ITEMS = 1000;
	// shortcut: depth cap only guards recursion; real EPUB TOCs reach depth 6, upgrade if deeper ones appear
	protected final int MAXIMUM_OUTLINE_DEPTH = 16;

	protected final float EXCLUSION_HEIGHT_FACTOR = 2.0f;

	protected Worker worker;
	protected SharedPreferences prefs;

	protected Document doc;

	protected String key;
	protected String mimetype;
	protected SeekableInputStream stream;
	protected byte[] buffer;
	private Uri docUri;
	private long docSize;

	protected boolean returnToLibraryActivity;
	protected boolean hasLoaded;
	protected boolean isReflowable;
	protected boolean fitPage;
	protected String title;
	protected ArrayList<OutlineActivity.Item> flatOutline;
	protected float layoutW, layoutH, layoutEm;
	protected float displayDPI;
	protected int canvasW, canvasH;
	protected float pageZoom;

	protected View currentBar;
	protected PageView pageView;
	protected View actionBar;
	protected TextView titleLabel;
	protected View searchButton;
	protected View searchBar;
	protected EditText searchText;
	protected View searchCloseButton;
	protected View searchBackwardButton;
	protected View searchForwardButton;
	protected View zoomButton;
	protected View backButton;
	protected View readerSettingsButton;
	protected View bookmarkToggleButton;
	protected View tocButton;
	protected View bookmarksButton;
	protected View bottomBar;
	protected View immersiveFooter;
	protected View backgroundLayout;
	protected View topBar;
	protected TextView pageLabel;
	protected TextView menuBookTitle;
	protected TextView menuBookAuthor;
	protected TextView immersiveFooterText;
	protected ProgressBar immersiveProgressBar;
	protected SeekBar pageSeekbar;
	protected ReaderUiController uiController;

	// Helper: convert dp to pixels
	protected int dpToPx(int dp) {
		return (int)(dp * getResources().getDisplayMetrics().density + 0.5f);
	}

	protected boolean pageCountChanged;
	protected int pageCount;
	protected int currentPage;
	protected int searchHitPage;
	protected String searchNeedle;
	protected boolean stopSearch;
	protected Stack<Integer> history;
	protected boolean wentBack;
	protected boolean toggledUI;
	protected Insets systemInsets = Insets.NONE;
	protected boolean newSearchHitPage;
	private int bottomBarPaddingLeft;
	private int bottomBarPaddingTop;
	private int bottomBarPaddingRight;
	private int bottomBarPaddingBottom;
	private int immersiveFooterPaddingLeft;
	private int immersiveFooterPaddingTop;
	private int immersiveFooterPaddingRight;
	private int immersiveFooterPaddingBottom;

	private String toHex(byte[] digest) {
		StringBuilder builder = new StringBuilder(2 * digest.length);
		for (byte b : digest)
			builder.append(String.format("%02x", b));
		return builder.toString();
	}

	private void openInput(Uri uri, long size, String mimetype) throws IOException {
		ContentResolver cr = getContentResolver();

		Log.i(APP, "Opening document " + uri);

		InputStream is = cr.openInputStream(uri);
		byte[] buf = null;
		int used = -1;
		try {
			final int limit = 8 * 1024 * 1024;
			if (size < 0) { // size is unknown
				buf = new byte[limit];
				used = is.read(buf);
				boolean atEOF = is.read() == -1;
				if (used < 0 || (used == limit && !atEOF)) // no or partial data
					buf = null;
			} else if (size <= limit) { // size is known and below limit
				buf = new byte[(int) size];
				used = is.read(buf);
				if (used < 0 || used < size) // no or partial data
					buf = null;
			}
			if (buf != null && buf.length != used) {
				byte[] newbuf = new byte[used];
				System.arraycopy(buf, 0, newbuf, 0, used);
				buf = newbuf;
			}
		} catch (OutOfMemoryError e) {
			buf = null;
		} finally {
			is.close();
		}

		if (buf != null) {
			Log.i(APP, "  Opening document from memory buffer of size " + buf.length);
			buffer = buf;
		} else {
			Log.i(APP, "  Opening document from cache copy");
			docUri = uri;
			docSize = size;
		}
	}

	public void onCreate(Bundle savedInstanceState) {
		applyReaderTheme();
		super.onCreate(savedInstanceState);
		requestWindowFeature(Window.FEATURE_NO_TITLE);
		getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

		DisplayMetrics metrics = new DisplayMetrics();
		getWindowManager().getDefaultDisplay().getMetrics(metrics);
		displayDPI = metrics.densityDpi;

		try {
			setContentView(R.layout.document_activity);
		} catch (RuntimeException inflateError) {
			Log.e(APP, "Failed to inflate document_activity layout", inflateError);
			Toast.makeText(this, getString(R.string.toast_no_document_uri), Toast.LENGTH_SHORT).show();
			finish();
			return;
		}
		actionBar = findViewById(R.id.action_bar);
		searchBar = findViewById(R.id.search_bar);
		bottomBar = findViewById(R.id.menu_bottom_bar);
		immersiveFooter = findViewById(R.id.immersive_footer);
		backgroundLayout = findViewById(R.id.background_layout);
		topBar = findViewById(R.id.menu_top_bar);



		if (bottomBar != null) {
			bottomBarPaddingLeft = bottomBar.getPaddingLeft();
			bottomBarPaddingTop = bottomBar.getPaddingTop();
			bottomBarPaddingRight = bottomBar.getPaddingRight();
			bottomBarPaddingBottom = bottomBar.getPaddingBottom();
		}
		if (immersiveFooter != null) {
			immersiveFooterPaddingLeft = immersiveFooter.getPaddingLeft();
			immersiveFooterPaddingTop = immersiveFooter.getPaddingTop();
			immersiveFooterPaddingRight = immersiveFooter.getPaddingRight();
			immersiveFooterPaddingBottom = immersiveFooter.getPaddingBottom();
		}

		currentBar = actionBar;

		Uri uri = getIntent().getData();
		mimetype = getIntent().getType();

		if (uri == null) {
			Toast.makeText(this, getString(R.string.toast_no_document_uri), Toast.LENGTH_SHORT).show();
			return;
		}

		returnToLibraryActivity = getIntent().getIntExtra(getComponentName().getPackageName() + ".ReturnToLibraryActivity", 0) != 0;

		key = uri.toString();

		Log.i(APP, "OPEN URI " + uri.toString());
		Log.i(APP, "  MAGIC (Intent) " + mimetype);

		title = "";
		long size = -1;
		Cursor cursor = null;

		try {
			cursor = getContentResolver().query(uri, null, null, null, null, null);
			if (cursor != null && cursor.moveToFirst()){
				int idx;

				idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
				if (idx >= 0 && cursor.getType(idx) == Cursor.FIELD_TYPE_STRING)
					title = cursor.getString(idx);

				idx = cursor.getColumnIndex(OpenableColumns.SIZE);
				if (idx >= 0 && cursor.getType(idx) == Cursor.FIELD_TYPE_INTEGER)
					size = cursor.getLong(idx);

				if (size == 0)
					size = -1;
			}
		} catch (Exception x) {
			// Ignore any exception and depend on default values for title
			// and size (unless one was decoded
		} finally {
			if (cursor != null)
				cursor.close();
		}

		Log.i(APP, "  NAME " + title);
		Log.i(APP, "  SIZE " + size);

		if (mimetype == null || mimetype.equals("application/octet-stream")) {
			mimetype = getContentResolver().getType(uri);
			Log.i(APP, "  MAGIC (Resolver) " + mimetype);
		}
		if (mimetype == null || mimetype.equals("application/octet-stream")) {
			mimetype = title;
			Log.i(APP, "  MAGIC (Filename) " + mimetype);
		}

		try {
			openInput(uri, size, mimetype);
		} catch (Exception x) {
			Log.e(APP, x.toString());
			String text = x.getMessage();
			if (text == null)
				text = x.getClass().getName();
			Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
		}

		titleLabel = (TextView)findViewById(R.id.title_label);
		titleLabel.setText(title);
		menuBookTitle = (TextView)findViewById(R.id.menu_book_title);
		menuBookAuthor = (TextView)findViewById(R.id.menu_book_author);
		if (menuBookTitle != null) {
			menuBookTitle.setText(title);
		}
		if (menuBookAuthor != null) {
			menuBookAuthor.setText("");
		}

		history = new Stack<Integer>();

		worker = new Worker(this);
		worker.start();

		prefs = getPreferences(Context.MODE_PRIVATE);
		layoutEm = prefs.getFloat("layoutEm", 8);
		fitPage = prefs.getBoolean("fitPage", false);
		currentPage = prefs.getInt(key, 0);
		searchHitPage = -1;
		hasLoaded = false;

		pageView = (PageView)findViewById(R.id.page_view);
		if (actionBar == null || searchBar == null || bottomBar == null || topBar == null || backgroundLayout == null || pageView == null) {
			Log.e(APP, "Missing required reader views. actionBar=" + actionBar
					+ " searchBar=" + searchBar
					+ " bottomBar=" + bottomBar
					+ " topBar=" + topBar
					+ " backgroundLayout=" + backgroundLayout
					+ " pageView=" + pageView);
			Toast.makeText(this, getString(R.string.toast_no_document_uri), Toast.LENGTH_SHORT).show();
			finish();
			return;
		}
		pageView.setActionListener(this);

		pageLabel = (TextView)findViewById(R.id.menu_page_text);
		immersiveFooterText = (TextView)findViewById(R.id.immersive_footer_text);
		immersiveProgressBar = (ProgressBar)findViewById(R.id.immersive_progress_bar);
		pageSeekbar = (SeekBar)findViewById(R.id.menu_seek_bar);
		if (pageSeekbar == null) {
			Log.e(APP, "Missing menu_seek_bar view in document_activity layout");
			Toast.makeText(this, getString(R.string.toast_no_document_uri), Toast.LENGTH_SHORT).show();
			finish();
			return;
		}
		pageSeekbar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
			public int newProgress = -1;
			public void onProgressChanged(SeekBar seekbar, int progress, boolean fromUser) {
				if (fromUser) {
					newProgress = progress;
					showPageNumber(progress + 1);
				}
			}
			public void onStartTrackingTouch(SeekBar seekbar) {}
			public void onStopTrackingTouch(SeekBar seekbar) {
				gotoPage(newProgress);
			}
		});

		searchButton = findViewById(R.id.search_button);
		if (searchButton == null) {
			Log.e(APP, "Missing search_button view in document_activity layout");
			Toast.makeText(this, getString(R.string.toast_no_document_uri), Toast.LENGTH_SHORT).show();
			finish();
			return;
		}
		backButton = findViewById(R.id.btn_back);
		readerSettingsButton = findViewById(R.id.btn_reader_settings);
		bookmarkToggleButton = findViewById(R.id.btn_bookmark_toggle);
		tocButton = findViewById(R.id.btn_toc);
		bookmarksButton = findViewById(R.id.btn_bookmarks);
		ImageView zoomIcon = (ImageView) findViewById(R.id.zoom_button);
		ImageView backIcon = (ImageView) backButton;
		ImageView settingsIcon = (ImageView) readerSettingsButton;
		ImageView bookmarkIcon = (ImageView) bookmarkToggleButton;
		ImageView tocIcon = (ImageView) tocButton;
		ImageView bookmarksIcon = (ImageView) bookmarksButton;
		ImageView searchCloseIcon = (ImageView) findViewById(R.id.search_close_button);
		ImageView searchBackwardIcon = (ImageView) findViewById(R.id.search_backward_button);
		ImageView searchForwardIcon = (ImageView) findViewById(R.id.search_forward_button);

		uiController = new ReaderUiController(
			backgroundLayout,
			topBar,
			bottomBar,
			immersiveFooter,
			titleLabel,
			pageLabel,
			immersiveFooterText,
			immersiveProgressBar,
			backIcon,
			settingsIcon,
			bookmarkIcon,
			tocIcon,
			bookmarksIcon,
			(ImageView) searchButton,
			zoomIcon,
			searchCloseIcon,
			searchBackwardIcon,
			searchForwardIcon
		);
		uiController.applyTheme(readBackgroundMode(), readFontChoice());

		if (backButton != null) {
			backButton.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					onBackPressed();
				}
			});
		}

		if (readerSettingsButton != null) {
			readerSettingsButton.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					onReaderSettingsRequested();
				}
			});
		}

		if (bookmarkToggleButton != null) {
			bookmarkToggleButton.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					onBookmarkToggleRequested();
				}
			});
		}

		if (tocButton != null) {
			tocButton.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					openOutlinePanel();
				}
			});
		}

		if (bookmarksButton != null) {
			bookmarksButton.setOnClickListener(new View.OnClickListener() {
				public void onClick(View v) {
					onBookmarksRequested();
				}
			});
		}

		searchButton.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				showSearch();
			}
		});
		searchText = (EditText)findViewById(R.id.search_text);
		searchText.setOnEditorActionListener(new TextView.OnEditorActionListener() {
			public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
				if (actionId == EditorInfo.IME_NULL && event.getAction() == KeyEvent.ACTION_DOWN) {
					search(1);
					return true;
				}
				if (actionId == EditorInfo.IME_ACTION_SEARCH) {
					search(1);
					return true;
				}
				return false;
			}
		});
		searchText.addTextChangedListener(new TextWatcher() {
			public void afterTextChanged(Editable s) {}
			public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
			public void onTextChanged(CharSequence s, int start, int before, int count) {
				resetSearch();
			}
		});
		searchCloseButton = findViewById(R.id.search_close_button);
		searchCloseButton.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				hideSearch();
			}
		});
		searchBackwardButton = findViewById(R.id.search_backward_button);
		searchBackwardButton.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				search(-1);
			}
		});
		searchForwardButton = findViewById(R.id.search_forward_button);
		searchForwardButton.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				search(1);
			}
		});

		zoomButton = findViewById(R.id.zoom_button);
		zoomButton.setOnClickListener(new View.OnClickListener() {
			public void onClick(View v) {
				fitPage = !fitPage;
				loadPage();
			}
		});

		backgroundLayout.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
				public WindowInsets onApplyWindowInsets(View v, WindowInsets windowInsets)
				{
					applyInsets(windowInsets);
					return windowInsets;
				}
		});

		if (Build.VERSION.SDK_INT >= 29)
			bottomBar.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
				public void onLayoutChange(View v, int left, int top, int right, int bottom, int oldLeft, int oldTop, int oldRight, int oldBottom) {
					View parent = (View) v.getParent();
					android.graphics.Rect exclusion;

					exclusion = new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight());
					v.setSystemGestureExclusionRects(Collections.singletonList(exclusion));

					int extended_top = parent.getHeight() - (int) (EXCLUSION_HEIGHT_FACTOR * v.getHeight());
					exclusion = new android.graphics.Rect(0, extended_top, parent.getWidth(), parent.getHeight());
					parent.setSystemGestureExclusionRects(Collections.singletonList(exclusion));
				}
			});
	}

	protected void showPageNumber(int pageNumber) {
		if (pageCountChanged && bottomBar.getVisibility() == View.VISIBLE)
		{
			// set width of longest possible text as minimum width this
			// ensures that the size of pageLabel doesn't change whether
			// it renders 1 / pageCount or pageCount / pageCount,
			// which makes pageSeekbar to the left of pageLabel also have
			// a stable width.

			TextPaint paint = pageLabel.getPaint();
			float maxWidth =
				pageLabel.getPaddingLeft() +
				paint.measureText(pageCount + " / " + pageCount) + // longest possible text
				pageLabel.getPaddingRight();
			int minWidth = (int) Math.ceil(maxWidth);
			if (minWidth > 0)
			{
				pageLabel.setMinWidth(minWidth);
				pageCountChanged = false;
			}
		}

		if (uiController != null) {
			uiController.updateProgress(pageNumber, pageCount);
		} else {
			pageLabel.setText(pageNumber + " / " + pageCount);
		}
	}

	protected int readBackgroundMode() {
		try {
			return (int) getSharedPreferences("library_prefs", MODE_PRIVATE).getFloat("background_mode", 0f);
		} catch (Throwable t) {
			return 0;
		}
	}

	private void applyReaderTheme() {
		switch (readBackgroundMode()) {
			case 1:
				setTheme(R.style.Theme_MuPdfReader_Cream);
				break;
			case 2:
				setTheme(R.style.Theme_MuPdfReader_Dark);
				break;
			default:
				setTheme(R.style.Theme_MuPdfReader);
				break;
		}
	}

	private int readFontChoice() {
		try {
			int fromIntent = getIntent().getIntExtra("font_choice", -1);
			if (fromIntent >= 0) {
				return fromIntent;
			}
			return (int) getSharedPreferences("library_prefs", MODE_PRIVATE).getFloat("font_choice", 0f);
		} catch (Throwable t) {
			return 0;
		}
	}

	protected void applyInsets(WindowInsets windowInsets) {
		systemInsets = Insets.NONE;
		Insets systemBarInsets = windowInsets.getInsets(WindowInsets.Type.systemBars());
		systemInsets = Insets.max(systemInsets, systemBarInsets);
		Insets cutoutInsets = windowInsets.getInsets(WindowInsets.Type.displayCutout());
		systemInsets = Insets.max(systemInsets, cutoutInsets);


		if (bottomBar != null) {
			bottomBar.setPadding(
				bottomBarPaddingLeft,
				bottomBarPaddingTop,
				bottomBarPaddingRight,
				bottomBarPaddingBottom + systemInsets.bottom
			);
		}
		if (immersiveFooter != null) {
			immersiveFooter.setPadding(
				immersiveFooterPaddingLeft,
				immersiveFooterPaddingTop,
				immersiveFooterPaddingRight,
				immersiveFooterPaddingBottom + systemInsets.bottom
			);
		}
	}

	public boolean onKeyUp(int keyCode, KeyEvent event) {
		switch (keyCode) {
		case KeyEvent.KEYCODE_PAGE_UP:
		case KeyEvent.KEYCODE_COMMA:
		case KeyEvent.KEYCODE_B:
			goBackward();
			return true;
		case KeyEvent.KEYCODE_PAGE_DOWN:
		case KeyEvent.KEYCODE_PERIOD:
		case KeyEvent.KEYCODE_SPACE:
			goForward();
			return true;
		case KeyEvent.KEYCODE_M:
			history.push(currentPage);
			return true;
		case KeyEvent.KEYCODE_T:
			if (!history.empty()) {
				currentPage = history.pop();
				loadPage();
			}
			return true;
		}
		return super.onKeyUp(keyCode, event);
	}

	public void onPageViewSizeChanged(int w, int h) {
		pageZoom = 1;
		canvasW = w;
		canvasH = h;
		layoutW = canvasW * 72 / displayDPI;
		layoutH = canvasH * 72 / displayDPI;
		if (!hasLoaded) {
			hasLoaded = true;
			openDocument();
		} else if (isReflowable) {
			relayoutDocument();
		} else {
			loadPage();
		}
	}

	public void onPageViewZoomChanged(float zoom) {
		if (zoom != pageZoom) {
			pageZoom = zoom;
			loadPage();
		}
	}

	// Copies the content URI to cacheDir once and reuses it on reopen (keyed by uri + size).
	// Runs on the worker thread. Returns null on failure so the caller can fall back to a stream.
	private File cacheCopy() {
		File dir = getCacheDir();
		File f = new File(dir, "doc-" + Integer.toHexString(docUri.toString().hashCode()) + "-" + docSize + ".bin");
		// shortcut: size-only cache key, same-size replacement of the source file is not detected, upgrade by keying on lastModified
		if (docSize >= 0 && f.length() == docSize)
			return f;
		File[] old = dir.listFiles(new FilenameFilter() {
			public boolean accept(File d, String name) { return name.startsWith("doc-") && !name.equals(f.getName()); }
		});
		if (old != null)
			for (File o : old)
				o.delete();
		try (InputStream in = getContentResolver().openInputStream(docUri);
			 OutputStream out = new FileOutputStream(f)) {
			if (in == null)
				throw new IOException("no input for " + docUri);
			byte[] b = new byte[64 * 1024];
			int n;
			while ((n = in.read(b)) != -1)
				out.write(b, 0, n);
		} catch (IOException e) {
			Log.w(APP, "cache copy failed, falling back to stream", e);
			f.delete();
			return null;
		}
		return f;
	}

	protected void openDocument() {
		worker.add(new Worker.Task() {
			boolean needsPassword;
			public void work() {
				Log.i(APP, "open document");
				if (buffer != null) {
					doc = Document.openDocument(buffer, mimetype);
				} else {
					File copy = cacheCopy();
					if (copy != null) {
						doc = Document.openDocument(copy.getPath(), mimetype);
					} else {
						try {
							doc = Document.openDocument(new ContentInputStream(getContentResolver(), docUri, docSize), mimetype);
						} catch (IOException e) {
							throw new RuntimeException(e);
						}
					}
				}
				needsPassword = doc.needsPassword();
			}
			public void run() {
				if (needsPassword)
					askPassword(R.string.dlog_password_message);
				else
					loadDocument();
			}
		});
	}

	protected void askPassword(int message) {
		final EditText passwordView = new EditText(this);
		passwordView.setInputType(EditorInfo.TYPE_TEXT_VARIATION_PASSWORD);
		passwordView.setTransformationMethod(PasswordTransformationMethod.getInstance());

		AlertDialog.Builder builder = new AlertDialog.Builder(this);
		builder.setTitle(R.string.dlog_password_title);
		builder.setMessage(message);
		builder.setView(passwordView);
		builder.setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface dialog, int id) {
				checkPassword(passwordView.getText().toString());
			}
		});
		builder.setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
			public void onClick(DialogInterface dialog, int id) {
				finish();
			}
		});
		builder.setOnCancelListener(new DialogInterface.OnCancelListener() {
			public void onCancel(DialogInterface dialog) {
				finish();
			}
		});
		builder.create().show();
	}

	protected void checkPassword(final String password) {
		worker.add(new Worker.Task() {
			boolean passwordOkay;
			public void work() {
				Log.i(APP, "check password");
				passwordOkay = doc.authenticatePassword(password);
			}
			public void run() {
				if (passwordOkay)
					loadDocument();
				else
					askPassword(R.string.dlog_password_retry);
			}
		});
	}

	public void onPause() {
		super.onPause();
		if (prefs != null) {
			SharedPreferences.Editor editor = prefs.edit();
			editor.putFloat("layoutEm", layoutEm);
			editor.putBoolean("fitPage", fitPage);
			editor.putInt(key, currentPage);
			editor.apply();
		}
	}

	@Override
	public void onDestroy() {
		super.onDestroy();
	}

	public void onBackPressed() {
		if (history.empty()) {
			super.onBackPressed();
			if (returnToLibraryActivity) {
				Intent intent = getPackageManager().getLaunchIntentForPackage(getComponentName().getPackageName());
				startActivity(intent);
			}
		} else {
			currentPage = history.pop();
			loadPage();
		}
	}

	public void onActivityResult(int request, int result, Intent data) {
		if (request == NAVIGATE_REQUEST && result >= RESULT_FIRST_USER)
			gotoPage(result - RESULT_FIRST_USER);
	}

	protected void showKeyboard() {
		InputMethodManager imm = (InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
		if (imm != null)
			imm.showSoftInput(searchText, 0);
	}

	protected void hideKeyboard() {
		InputMethodManager imm = (InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
		if (imm != null)
			imm.hideSoftInputFromWindow(searchText.getWindowToken(), 0);
	}

	protected void resetSearch() {
		stopSearch = true;
		searchHitPage = -1;
		searchNeedle = null;
		pageView.resetHits();
	}

	protected void runSearch(final int startPage, final int direction, final String needle) {
		stopSearch = false;
		worker.add(new Worker.Task() {
			int searchPage = startPage;
			public void work() {
				if (stopSearch || needle != searchNeedle)
					return;
				for (int i = 0; i < 9; ++i) {
					Log.i(APP, "search page " + searchPage);
					Page page = doc.loadPage(searchPage);
					Quad[][] hits = page.search(searchNeedle);
					page.destroy();
					if (hits != null && hits.length > 0) {
						newSearchHitPage = true;
						searchHitPage = searchPage;
						break;
					}
					searchPage += direction;
					if (searchPage < 0 || searchPage >= pageCount)
						break;
				}
			}
			public void run() {
				if (stopSearch || needle != searchNeedle) {
					showPageNumber(currentPage + 1);
				} else if (searchHitPage == currentPage) {
					loadPage();
				} else if (searchHitPage >= 0) {
					history.push(currentPage);
					currentPage = searchHitPage;
					loadPage();
				} else {
					if (searchPage >= 0 && searchPage < pageCount) {
						showPageNumber(searchPage + 1);
						worker.add(this);
					} else {
						showPageNumber(currentPage + 1);
						Log.i(APP, "search not found");
						Toast.makeText(DocumentActivity.this, getString(R.string.toast_search_not_found), Toast.LENGTH_SHORT).show();
					}
				}
			}
		});
	}

	protected void search(int direction) {
		hideKeyboard();
		int startPage;
		if (searchHitPage == currentPage)
			startPage = currentPage + direction;
		else
			startPage = currentPage;
		searchHitPage = -1;
		searchNeedle = searchText.getText().toString();
		if (searchNeedle.length() == 0)
			searchNeedle = null;
		if (searchNeedle != null)
			if (startPage >= 0 && startPage < pageCount)
				runSearch(startPage, direction, searchNeedle);
	}

	protected void loadDocument() {
		worker.add(new Worker.Task() {
			public void work() {
				try {
					Log.i(APP, "load document");
					String metaTitle = doc.getMetaData(Document.META_INFO_TITLE);
					if (metaTitle != null && !metaTitle.equals(""))
						title = metaTitle;
					isReflowable = doc.isReflowable();
					if (isReflowable) {
						Log.i(APP, "layout document");
						doc.layout(layoutW, layoutH, layoutEm);
					}
					pageCount = doc.countPages();
					pageCountChanged = true;
				} catch (Throwable x) {
					doc = null;
					pageCount = 1;
					pageCountChanged = true;
					currentPage = 0;
					throw x;
				}
			}
			public void run() {
				pageCountChanged = true;
				if (currentPage < 0 || currentPage >= pageCount)
					currentPage = 0;
				titleLabel.setText(title);
				if (!isReflowable)
					zoomButton.setVisibility(View.VISIBLE);
				loadPage();
				loadOutline();
			}
		});
	}

	protected void relayoutDocument() {
		worker.add(new Worker.Task() {
			public void work() {
				try {
					long mark = doc.makeBookmark(doc.locationFromPageNumber(currentPage));
					Log.i(APP, "relayout document");
					doc.layout(layoutW, layoutH, layoutEm);
					pageCount = doc.countPages();
					currentPage = doc.pageNumberFromLocation(doc.findBookmark(mark));
				} catch (Throwable x) {
					pageCount = 1;
					currentPage = 0;
					throw x;
				}
			}
			public void run() {
				history.clear();
				pageCountChanged = true;
				loadPage();
				loadOutline();
			}
		});
	}

	private void loadOutline() {
		worker.add(new Worker.Task() {
			boolean outlineTruncated = false;
			private void flattenOutline(Outline[] outline, String indent, int depth) {
				for (Outline node : outline) {
					if (node.title != null)
					{
						int outlinePage = doc.pageNumberFromLocation(doc.resolveLink(node));
						if (flatOutline.size() >= MAXIMUM_OUTLINE_ITEMS)
							outlineTruncated = true;
						else
							flatOutline.add(new OutlineActivity.Item(indent + node.title, node.uri, outlinePage));
					}
					if (node.down != null)
					{
						if (depth >= MAXIMUM_OUTLINE_DEPTH || flatOutline.size() >= MAXIMUM_OUTLINE_ITEMS)
							outlineTruncated = true;
						else
							flattenOutline(node.down, indent + "    ", depth + 1);
					}
				}
			}
			public void work() {
				Log.i(APP, "load outline");
				Outline[] outline = doc.loadOutline();
				if (outline != null) {
					flatOutline = new ArrayList<OutlineActivity.Item>();
					flattenOutline(outline, "", 0);
				} else {
					flatOutline = null;
				}
			}
			public void run() {
				if (tocButton != null) {
					tocButton.setVisibility(flatOutline != null ? View.VISIBLE : View.GONE);
				}
				if (outlineTruncated)
					Toast.makeText(DocumentActivity.this, getString(R.string.toast_outline_too_large), Toast.LENGTH_SHORT).show();
			}
		});
	}

	private void openOutlinePanel() {
		if (flatOutline == null || flatOutline.isEmpty()) {
			onTocRequested();
			return;
		}

		Intent intent = new Intent(DocumentActivity.this, OutlineActivity.class);
		Bundle bundle = new Bundle();
		bundle.putInt("POSITION", currentPage);
		bundle.putSerializable("OUTLINE", flatOutline);
		intent.putExtras(bundle);
		startActivityForResult(intent, NAVIGATE_REQUEST);
	}

	protected void loadPage() {
		final int pageNumber = currentPage;
		final float zoom = pageZoom;
		stopSearch = true;
		worker.add(new Worker.Task() {
			public Bitmap bitmap;
			public Rect[] linkBounds;
			public String[] linkURIs;
			public Quad[][] hits;
			public void work() {
				try {
					Log.i(APP, "load page " + pageNumber);
					Page page = doc.loadPage(pageNumber);
					Log.i(APP, "draw page " + pageNumber + " zoom=" + zoom);
					Matrix ctm;
					if (fitPage)
						ctm = AndroidDrawDevice.fitPage(page, canvasW, canvasH);
					else
						ctm = AndroidDrawDevice.fitPageWidth(page, canvasW);
					Link[] links = page.getLinks();
					if (links == null)
					{
						linkBounds = new Rect[0];
						linkURIs = new String[0];
					}
					else
					{
						linkBounds = new Rect[links.length];
						linkURIs = new String[links.length];
						for (int i = 0; i < links.length; i++)
						{
							linkBounds[i] = links[i].getBounds().transform(ctm);
							linkURIs[i] = links[i].getURI();
						}
					}
					if (searchNeedle != null) {
						hits = page.search(searchNeedle);
						if (hits != null)
							for (Quad[] hit : hits)
								for (Quad chr : hit)
									chr.transform(ctm);
					}
					if (zoom != 1)
						ctm.scale(zoom);
					bitmap = AndroidDrawDevice.drawPage(page, ctm);
				} catch (Throwable x) {
					Log.e(APP, x.getMessage());
				}
			}
			public void run() {
				if (bitmap != null)
					pageView.setBitmap(bitmap, zoom, wentBack, toggledUI, newSearchHitPage, linkBounds, linkURIs, hits);
				else
					pageView.setError();
				showPageNumber(currentPage + 1);
				pageSeekbar.setMax(pageCount - 1);
				pageSeekbar.setProgress(pageNumber);
				wentBack = false;
				toggledUI = false;
				newSearchHitPage = false;
			}
		});
	}

	protected void showSearch() {
		currentBar = searchBar;
		actionBar.setVisibility(View.GONE);
		searchBar.setVisibility(View.VISIBLE);
		searchBar.requestFocus();
		showKeyboard();
	}

	protected void hideSearch() {
		currentBar = actionBar;
		actionBar.setVisibility(View.VISIBLE);
		searchBar.setVisibility(View.GONE);
		hideKeyboard();
		resetSearch();
	}

	public void toggleUI() {
		toggledUI = true;
		if (bottomBar.getVisibility() == View.VISIBLE) {
			if (uiController != null) {
				uiController.setBarsVisible(false, currentBar, true);
			} else {
				topBar.setVisibility(View.GONE);
				currentBar.setVisibility(View.GONE);
				bottomBar.setVisibility(View.GONE);
				if (immersiveFooter != null)
					immersiveFooter.setVisibility(View.VISIBLE);
			}
			onReaderUiVisibilityChanged(false);
			if (currentBar == searchBar)
				hideKeyboard();
		} else {
			if (uiController != null) {
				uiController.setBarsVisible(true, currentBar, true);
			} else {
				topBar.setVisibility(View.VISIBLE);
				currentBar.setVisibility(View.VISIBLE);
				bottomBar.setVisibility(View.VISIBLE);
				if (immersiveFooter != null)
					immersiveFooter.setVisibility(View.GONE);
			}
			onReaderUiVisibilityChanged(true);
			showPageNumber(currentPage + 1);
			if (currentBar == searchBar) {
				searchBar.requestFocus();
				showKeyboard();
			}
		}
	}

	/**
	 * Lightweight integration hook for host-specific behavior.
	 * Override in custom builds if UI visibility events must be forwarded.
	 */
	protected void onReaderUiVisibilityChanged(boolean visible) {
		// no-op by default
	}

	/**
	 * Host integration hook for reader settings action.
	 */
	protected void onReaderSettingsRequested() {
		// no-op by default
	}

	/**
	 * Host integration hook for bookmark toggle action.
	 */
	protected void onBookmarkToggleRequested() {
		// no-op by default
	}

	/**
	 * Host integration hook when TOC action is requested but no outline is available.
	 */
	protected void onTocRequested() {
		// no-op by default
	}

	/**
	 * Host integration hook for bookmarks list action.
	 */
	protected void onBookmarksRequested() {
		// no-op by default
	}

	public void goBackward() {
		if (currentPage > 0) {
			wentBack = true;
			currentPage --;
			loadPage();
		}
	}

	public void goForward() {
		if (currentPage < pageCount - 1) {
			currentPage ++;
			loadPage();
		}
	}

	public void gotoPage(int p) {
		if (p >= 0 && p < pageCount && p != currentPage) {
			history.push(currentPage);
			currentPage = p;
			loadPage();
		}
	}

	public void gotoPage(String uri) {
		gotoPage(doc.pageNumberFromLocation(doc.resolveLink(uri)));
	}

	public void gotoURI(String uri) {
		Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
		intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_WHEN_TASK_RESET); // FLAG_ACTIVITY_NEW_DOCUMENT in API>=21
		try {
			startActivity(intent);
		} catch (FileUriExposedException x) {
			Log.e(APP, x.toString());
			Toast.makeText(DocumentActivity.this, getString(R.string.toast_file_uris_not_allowed) + uri, Toast.LENGTH_LONG).show();
		} catch (Throwable x) {
			Log.e(APP, x.getMessage());
			Toast.makeText(DocumentActivity.this, x.getMessage(), Toast.LENGTH_SHORT).show();
		}
	}
}
