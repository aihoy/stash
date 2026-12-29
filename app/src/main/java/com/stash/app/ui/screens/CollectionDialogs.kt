package com.stash.app.ui.screens

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.stash.app.data.db.CollectionEntity
import com.stash.app.data.db.SaveEntity
import com.stash.app.ui.components.StashImage
import com.stash.app.ui.model.LibraryCollection
import com.stash.app.ui.theme.StashMotion
import com.stash.app.ui.theme.StashRadius
import com.stash.app.ui.theme.StashSpacing
import com.stash.app.ui.theme.cardBorder
import com.stash.app.ui.theme.subtleBorder

const val MAX_COLLECTION_NAME = 60

@Suppress("DEPRECATION")
@Composable
fun StashTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = {
            Text(
                text = placeholder,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        },
        label = label?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = minLines,
        visualTransformation = visualTransformation,
        shape = RoundedCornerShape(StashRadius.input),
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.70f),
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            cursorColor = MaterialTheme.colorScheme.primary,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedLabelColor = MaterialTheme.colorScheme.primary,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
}

@Composable
private fun DialogCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StashRadius.sheet),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = MaterialTheme.colorScheme.cardBorder,
    ) {
        content()
    }
}

@Composable
fun NewCollectionDialog(
    name: String,
    onNameChange: (String) -> Unit,
    coverUri: Uri?,
    onPickCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onDismiss: () -> Unit,
    onCreate: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        DialogCard {
            Column(modifier = Modifier.padding(StashSpacing.xl)) {
                Text(
                    text = "New collection",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(16.dp))
                StashTextField(
                    value = name,
                    onValueChange = { onNameChange(it.take(MAX_COLLECTION_NAME)) },
                    placeholder = "Collection name",
                    label = "Name",
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Cover photo (optional)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        onClick = onPickCover,
                        modifier = Modifier.size(82.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (coverUri != null) {
                                StashImage(
                                    model = coverUri,
                                    modifier = Modifier.fillMaxSize(),
                                    iconSize = 26.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = "Choose cover photo",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        TextButton(
                            onClick = onPickCover,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(if (coverUri == null) "Choose from gallery" else "Change cover")
                        }
                        if (coverUri != null) {
                            TextButton(
                                onClick = onRemoveCover,
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = "Remove cover",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = onCreate,
                        enabled = name.isNotBlank(),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                    ) {
                        Text("Create", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun RenameCollectionDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    Dialog(onDismissRequest = onDismiss) {
        DialogCard {
            Column(modifier = Modifier.padding(StashSpacing.xl)) {
                Text(
                    text = "Rename collection",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(16.dp))
                StashTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_COLLECTION_NAME) },
                    placeholder = "Collection name",
                    label = "Name",
                )
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = { onRename(name.trim()) },
                        enabled = name.isNotBlank() && name.trim() != initialName,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                    ) {
                        Text("Rename", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteCollectionDialog(
    collection: LibraryCollection,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val count = collection.saveCount
    val message = if (count == 0) {
        "\"${collection.name}\" is empty. It will be removed from your library."
    } else {
        "\"${collection.name}\" will be deleted. The $count ${if (count == 1) "save" else "saves"} inside will stay in Saves without a collection."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(StashRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Delete collection?",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text("Move to Trash", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = RoundedCornerShape(50)) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
fun SheetAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    tint: Color? = null,
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        tint != null -> tint
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(StashRadius.media),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = contentColor,
        border = MaterialTheme.colorScheme.subtleBorder,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionOptionsSheet(
    collection: LibraryCollection,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onChangeCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleFavourite: () -> Unit,
    onDelete: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        shape = RoundedCornerShape(topStart = StashRadius.sheet, topEnd = StashRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outline) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = StashSpacing.lg, end = StashSpacing.lg, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(StashSpacing.xs),
        ) {
            Text(
                text = collection.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
            SheetAction(label = "Rename", icon = Icons.Rounded.Edit, onClick = onRename)
            SheetAction(
                label = "Change cover",
                icon = Icons.Rounded.Image,
                onClick = onChangeCover,
            )
            SheetAction(
                label = "Remove cover",
                icon = Icons.Rounded.ImageNotSupported,
                onClick = onRemoveCover,
                enabled = collection.coverPath != null,
            )
            SheetAction(
                label = if (collection.pinned) "Unpin" else "Pin",
                icon = Icons.Rounded.PushPin,
                onClick = onTogglePin,
                tint = if (collection.pinned) MaterialTheme.colorScheme.primary else null,
            )
            SheetAction(
                label = if (collection.favourite) "Remove favourite" else "Favourite",
                icon = Icons.Rounded.Star,
                onClick = onToggleFavourite,
                tint = if (collection.favourite) MaterialTheme.colorScheme.primary else null,
            )
            SheetAction(
                label = "Delete collection",
                icon = Icons.Rounded.Delete,
                onClick = onDelete,
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun DeleteSavesDialog(
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(StashRadius.sheet),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = if (count == 1) "Move this save to Trash?" else "Move $count saves to Trash?",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Text(
                text = if (count == 1) {
                    "You can restore it from Settings \u2192 Trash until it is permanently deleted."
                } else {
                    "You can restore them from Settings \u2192 Trash until they are permanently deleted."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text("Move to Trash", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = RoundedCornerShape(50)) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
    )
}

@Composable
fun EditSaveDialog(
    save: SaveEntity,
    collections: List<CollectionEntity>,
    onDismiss: () -> Unit,
    onSave: (title: String, note: String, collectionId: String?) -> Unit,
) {
    var title by rememberSaveable(save.id) { mutableStateOf(save.title) }
    var note by rememberSaveable(save.id) { mutableStateOf(save.note) }
    var collectionId by rememberSaveable(save.id) { mutableStateOf(save.collectionId) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(StashRadius.sheet),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = MaterialTheme.colorScheme.cardBorder,
        ) {
            Column(
                modifier = Modifier
                    .padding(22.dp)
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "Edit save",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(16.dp))
                StashTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = "Title",
                    label = "Title",
                )
                Spacer(Modifier.height(12.dp))
                StashTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = "Add a note",
                    label = "Note",
                    singleLine = false,
                    minLines = 3,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Collection",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChoicePill(
                        label = "No collection",
                        selected = collectionId == null,
                        onClick = { collectionId = null },
                    )
                    collections.forEach { collection ->
                        ChoicePill(
                            label = collection.name,
                            selected = collectionId == collection.id,
                            onClick = { collectionId = collection.id },
                        )
                    }
                }
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(50),
                    ) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = { onSave(title.trim(), note.trim(), collectionId) },
                        enabled = title.isNotBlank(),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                    ) {
                        Text("Save", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = StashMotion.standardSpec(),
        label = "choicePillContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = StashMotion.standardSpec(),
        label = "choicePillContent",
    )
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(StashRadius.pill),
        color = containerColor,
        contentColor = contentColor,
        border = if (selected) null else MaterialTheme.colorScheme.subtleBorder,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp),
        )
    }
}
