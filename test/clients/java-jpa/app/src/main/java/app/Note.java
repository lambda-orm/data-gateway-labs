package app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity(name = "Notes")
@Table(name = "note")
public class Note {
	@Id
	@Column(name = "n_id")
	public Integer id;
	@Column(name = "n_comment")
	public String comment;
	@Column(name = "n_size")
	public Integer size;
}
