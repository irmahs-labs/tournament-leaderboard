-- An invited person's email is deleted with the invite, about a week after it expires, but the notice
-- to the other admins kept it for up to a year. New notices leave it out; this takes it out of the
-- old ones. The version before this one only shows those without an email.

UPDATE notifications SET payload = payload - 'email'
WHERE kind = 'ADMIN_CHANGE' AND payload ->> 'change' = 'ADMIN_INVITED';
