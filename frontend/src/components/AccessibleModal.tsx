import React, { useEffect, useId, useRef } from 'react';
import { Box, IconButton, Typography } from '@mui/material';
import CloseIcon from '@mui/icons-material/Close';

interface AccessibleModalProps {
  open: boolean;
  title: string;
  onClose: () => void;
  children: React.ReactNode;
}

/**
 * Native <dialog> modal adhering to modern web dialog accessibility guidance:
 * - Uses showModal() for built-in top-layer, inert background, Esc dismissal, and focus return.
 * - Omits redundant role="dialog" / aria-modal attributes.
 * - Resets dialog.returnValue on close.
 */
export const AccessibleModal: React.FC<AccessibleModalProps> = ({ open, title, onClose, children }) => {
  const dialogRef = useRef<HTMLDialogElement | null>(null);
  const titleId = useId();

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;

    if (open && !dialog.open) {
      dialog.showModal();
    } else if (!open && dialog.open) {
      dialog.close();
    }
  }, [open]);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    const handleClose = () => {
      dialog.returnValue = '';
      onClose();
    };
    dialog.addEventListener('close', handleClose);
    return () => dialog.removeEventListener('close', handleClose);
  }, [onClose]);

  return (
    <dialog ref={dialogRef} className="sp-native-dialog" aria-labelledby={titleId}>
      <Box sx={{ p: 3 }}>
        <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', mb: 2 }}>
          <Typography id={titleId} variant="h2" component="h1" sx={{ fontSize: '1.25rem' }}>
            {title}
          </Typography>
          <IconButton aria-label={`Close ${title}`} onClick={() => dialogRef.current?.close()}>
            <CloseIcon />
          </IconButton>
        </Box>
        {children}
      </Box>
    </dialog>
  );
};
